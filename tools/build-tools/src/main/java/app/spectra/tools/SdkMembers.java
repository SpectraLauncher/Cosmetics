package app.spectra.tools;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Includes identity members that sparse Fabric mappings deliberately omit. */
public final class SdkMembers {
    public static void main(String[] args) throws Exception {
        StringBuilder text = new StringBuilder();
        try (ZipFile zip = new ZipFile(args[0])) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (!entry.getName().endsWith(".class")) continue;
                String owner = entry.getName().substring(0, entry.getName().length() - 6);
                new ClassReader(zip.getInputStream(entry)).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                        text.append("f\t").append(owner).append('\t').append(name).append('\t').append(desc).append('\n');
                        return null;
                    }
                    @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                        text.append("m\t").append(owner).append('\t').append(name).append('\t').append(desc).append('\n');
                        return null;
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
        }
        Files.writeString(Path.of(args[1]), text);
    }
}
