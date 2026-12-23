package app.spectra.cosmetics.core;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Just enough PNG to recolor a cosmetic texture on every game version without
 * touching the game's image classes: 8-bit greyscale, RGB, palette or RGBA,
 * not interlaced. Anything else is refused and the authored texture is kept.
 */
public final class Png {
    public final int width, height;
    /** ARGB, row by row. */
    public final int[] pixels;

    public Png(int width, int height, int[] pixels) {
        if (width <= 0 || height <= 0 || pixels.length != width * height) throw new IllegalArgumentException("bad image size");
        this.width = width; this.height = height; this.pixels = pixels;
    }

    private static final byte[] SIGNATURE = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
    private static final int MAX_SIDE = 2048;

    public static Png read(byte[] file) throws IOException {
        for (int i = 0; i < 8; i++) if (file.length < 8 || file[i] != SIGNATURE[i]) throw new IOException("not a PNG");
        int at = 8, width = 0, height = 0, type = -1;
        byte[] palette = null, alpha = null;
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        while (at + 8 <= file.length) {
            int length = int32(file, at);
            String name = new String(file, at + 4, 4, StandardCharsets.US_ASCII);
            int start = at + 8;
            if (length < 0 || start + length + 4 > file.length) throw new IOException("truncated PNG");
            if (name.equals("IHDR")) {
                width = int32(file, start); height = int32(file, start + 4);
                int depth = file[start + 8] & 255; type = file[start + 9] & 255;
                if (depth != 8 || (type != 0 && type != 2 && type != 3 && type != 4 && type != 6) || file[start + 12] != 0) throw new IOException("unsupported PNG layout");
                if (width <= 0 || height <= 0 || width > MAX_SIDE || height > MAX_SIDE) throw new IOException("unsupported PNG size");
            } else if (name.equals("PLTE")) palette = copy(file, start, length);
            else if (name.equals("tRNS")) alpha = copy(file, start, length);
            else if (name.equals("IDAT")) data.write(file, start, length);
            else if (name.equals("IEND")) break;
            at = start + length + 4;
        }
        if (type < 0) throw new IOException("PNG without a header");
        int channels = type == 0 || type == 3 ? 1 : type == 4 ? 2 : type == 2 ? 3 : 4;
        int stride = width * channels;
        byte[] raw = new byte[(stride + 1) * height];
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(data.toByteArray());
            int read = 0;
            while (read < raw.length && !inflater.finished()) {
                int count = inflater.inflate(raw, read, raw.length - read);
                if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) break;
                read += count;
            }
            if (read != raw.length) throw new IOException("truncated PNG data");
        } catch (DataFormatException error) {
            throw new IOException("corrupt PNG data", error);
        } finally { inflater.end(); }
        byte[] previous = new byte[stride], row = new byte[stride];
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            int filter = raw[y * (stride + 1)] & 255;
            System.arraycopy(raw, y * (stride + 1) + 1, row, 0, stride);
            unfilter(filter, row, previous, channels);
            for (int x = 0; x < width; x++) {
                int i = x * channels, r, g, b, a = 255;
                if (type == 3) {
                    int index = row[i] & 255;
                    if (palette == null || index * 3 + 2 >= palette.length) throw new IOException("bad palette index");
                    r = palette[index * 3] & 255; g = palette[index * 3 + 1] & 255; b = palette[index * 3 + 2] & 255;
                    if (alpha != null && index < alpha.length) a = alpha[index] & 255;
                } else if (type == 0 || type == 4) {
                    r = g = b = row[i] & 255;
                    if (type == 4) a = row[i + 1] & 255;
                } else {
                    r = row[i] & 255; g = row[i + 1] & 255; b = row[i + 2] & 255;
                    if (type == 6) a = row[i + 3] & 255;
                }
                pixels[y * width + x] = a << 24 | r << 16 | g << 8 | b;
            }
            byte[] swap = previous; previous = row; row = swap;
        }
        return new Png(width, height, pixels);
    }

    private static void unfilter(int filter, byte[] row, byte[] up, int bpp) throws IOException {
        for (int i = 0; i < row.length; i++) {
            int left = i >= bpp ? row[i - bpp] & 255 : 0, above = up[i] & 255, corner = i >= bpp ? up[i - bpp] & 255 : 0;
            int value;
            switch (filter) {
                case 0: continue;
                case 1: value = left; break;
                case 2: value = above; break;
                case 3: value = (left + above) >> 1; break;
                case 4: {
                    int p = left + above - corner, pa = Math.abs(p - left), pb = Math.abs(p - above), pc = Math.abs(p - corner);
                    value = pa <= pb && pa <= pc ? left : pb <= pc ? above : corner;
                    break;
                }
                default: throw new IOException("unknown PNG filter");
            }
            row[i] = (byte) (row[i] + value);
        }
    }

    /** An RGBA PNG the games' own texture loaders accept. */
    public byte[] write() {
        byte[] raw = new byte[(width * 4 + 1) * height];
        for (int y = 0, at = 0; y < height; y++) {
            raw[at++] = 0;
            for (int x = 0; x < width; x++) {
                int argb = pixels[y * width + x];
                raw[at++] = (byte) (argb >> 16); raw[at++] = (byte) (argb >> 8); raw[at++] = (byte) argb; raw[at++] = (byte) (argb >>> 24);
            }
        }
        Deflater deflater = new Deflater();
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try {
            deflater.setInput(raw); deflater.finish();
            byte[] buffer = new byte[8192];
            while (!deflater.finished()) packed.write(buffer, 0, deflater.deflate(buffer));
        } finally { deflater.end(); }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            out.write(SIGNATURE);
            ByteArrayOutputStream header = new ByteArrayOutputStream();
            DataOutputStream fields = new DataOutputStream(header);
            fields.writeInt(width); fields.writeInt(height); fields.write(new byte[] {8, 6, 0, 0, 0});
            chunk(out, "IHDR", header.toByteArray());
            chunk(out, "IDAT", packed.toByteArray());
            chunk(out, "IEND", new byte[0]);
        } catch (IOException impossible) { throw new IllegalStateException(impossible); }
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String name, byte[] body) throws IOException {
        DataOutputStream stream = new DataOutputStream(out);
        byte[] type = name.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32(); crc.update(type); crc.update(body);
        stream.writeInt(body.length); stream.write(type); stream.write(body); stream.writeInt((int) crc.getValue());
    }

    private static int int32(byte[] b, int at) {
        return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255;
    }

    private static byte[] copy(byte[] from, int start, int length) {
        byte[] out = new byte[length];
        System.arraycopy(from, start, out, 0, length);
        return out;
    }
}
