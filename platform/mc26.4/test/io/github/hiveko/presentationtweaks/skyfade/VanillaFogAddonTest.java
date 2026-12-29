package io.github.hiveko.presentationtweaks.skyfade;

import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VanillaFogAddonTest {
    @Test
    void findsTheFogInsertionPointAndSkipsCommentsAndMalformedLines() throws ReflectiveOperationException {
        var lookup = MethodHandles.privateLookupIn(VanillaFogAddon.class, MethodHandles.lookup());
        var fog = (Pattern) lookup.findStaticVarHandle(VanillaFogAddon.class, "RENDER_FOG", Pattern.class).get();
        String statement = "float renderDistanceValue = linear_fog_value(length(p), start, end);";
        for (String newline : List.of("\n", "\r\n")) {
            String prefix = "// " + statement + newline + "\t    " + statement + " // fog" + newline;
            var matcher = fog.matcher(prefix + "    draw();");
            assertTrue(matcher.find());
            assertEquals("\t    ", matcher.group(1));
            assertEquals(prefix.length(), matcher.end());
            assertFalse(matcher.find());
        }
        assertFalse(fog.matcher(" ".repeat(40000) + "float invalid\n").find());
        assertFalse(fog.matcher(statement.replace(";", "") + "\n").find());
    }
}
