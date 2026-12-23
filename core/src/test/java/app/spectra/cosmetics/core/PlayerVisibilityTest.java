package app.spectra.cosmetics.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerVisibilityTest {
    private JsonObject geometry(String parts) {
        return JsonParser.parseString("{\"minecraft:geometry\":[{\"description\":{\"texture_width\":16,\"texture_height\":16" +
            (parts == null ? "" : ",\"spectra_hidden_parts\":" + parts) + "},\"bones\":[{\"name\":\"root\",\"pivot\":[0,24,0]}]}]}").getAsJsonObject();
    }
    @Test void hidingBelongsToEachModelAndIsPreservedByOutlineConstruction() {
        assertTrue(Model.parse(geometry("[\"head\"]")).hidesHead());
        assertFalse(Model.parse(geometry(null)).hidesHead());
        assertFalse(Model.empty().hidesHead());
        assertTrue(Model.outline(geometry("[\"head\"]"), .2f).hidesHead());
        assertFalse(Model.parse(geometry("[]")).hidesHead());
    }
    @Test void unsupportedAndDuplicatePartsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> Model.parse(geometry("[\"body\"]")));
        assertThrows(IllegalArgumentException.class, () -> Model.parse(geometry("[\"head\",\"head\"]")));
    }
}
