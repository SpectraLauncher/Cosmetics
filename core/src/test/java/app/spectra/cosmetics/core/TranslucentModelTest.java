package app.spectra.cosmetics.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TranslucentModelTest {
    private JsonObject geometry(String mode) {
        return JsonParser.parseString("{\"minecraft:geometry\":[{\"description\":{\"texture_width\":64,\"texture_height\":64" +
                (mode == null ? "" : ",\"spectra_translucent\":" + mode) + "},\"bones\":[]}]}").getAsJsonObject();
    }
    @Test void translucentModelsKeepAnOpaqueOutlineAndDoNotChangeCutoutDefaults() {
        assertTrue(Model.parse(geometry("true")).translucent());
        assertFalse(Model.parse(geometry("false")).translucent());
        assertFalse(Model.parse(geometry(null)).translucent());
        assertFalse(Model.empty().translucent());
        assertFalse(Model.outline(geometry("true"), .2f).translucent());
        for (String invalid : new String[]{"\"true\"", "1", "null", "[]"})
            assertThrows(IllegalArgumentException.class, () -> Model.parse(geometry(invalid)));
    }
}
