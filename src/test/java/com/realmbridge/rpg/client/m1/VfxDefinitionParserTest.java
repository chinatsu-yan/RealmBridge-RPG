package com.realmbridge.rpg.client.m1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.realmbridge.rpg.client.render.vfx.VfxDefinition;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class VfxDefinitionParserTest {
    private static final Set<String> VALID_EMITTER_TYPES = Set.of(
        "burst", "cone", "line", "ring", "sphere", "spiral", "trail"
    );

    private static final Set<String> REGISTERED_PARTICLES = Set.of(
        "realmbridge:rpg_vfx",
        "realmbridge:black_flame_spark",
        "realmbridge:holy_starburst",
        "realmbridge:frost_shard",
        "realmbridge:lightning_arc",
        "realmbridge:ink_sword_drop",
        "realmbridge:azure_lotus_petal",
        "realmbridge:pillfire_mist",
        "realmbridge:blood_spear_spark",
        "realmbridge:perfect_dodge_flash",
        "realmbridge:talisman_seal"
    );

    @Test
    void all69VfxAssetJsonFilesParseCleanlyWithValidParticlesAndLayers() throws IOException {
        Path vfxDir = Path.of("src/main/resources/assets/realmbridge/vfx");
        assertTrue(Files.isDirectory(vfxDir), "Expected assets/realmbridge/vfx directory");

        List<Path> jsonFiles;
        try (Stream<Path> stream = Files.list(vfxDir)) {
            jsonFiles = stream
                .filter(p -> p.getFileName().toString().endsWith(".json"))
                .sorted()
                .toList();
        }
        assertEquals(69, jsonFiles.size(), "Expected all 69 VFX JSON recipes");

        int slashCount = 0;
        int beamCount = 0;
        int shieldCount = 0;
        int afterimageCount = 0;

        for (Path file : jsonFiles) {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            String stem = file.getFileName().toString().replace(".json", "");

            VfxDefinition def = VfxDefinition.fromJson(stem, obj);
            assertEquals(stem, def.id(), "VFX id mismatch in " + file);
            assertTrue(def.durationTicks() > 0, "duration_ticks must be positive in " + file);
            assertFalse(def.depthWrite(), "Shader-safe VFX must keep depth_write=false in " + file);
            assertFalse(def.emitters().isEmpty(), "Expected at least one emitter in " + file);

            for (VfxDefinition.EmitterDef emitter : def.emitters()) {
                assertTrue(
                    VALID_EMITTER_TYPES.contains(emitter.type()),
                    "Unknown emitter type '" + emitter.type() + "' in " + file
                );
                assertTrue(
                    REGISTERED_PARTICLES.contains(emitter.particle()),
                    "Unregistered particle '" + emitter.particle() + "' in " + file
                );
                assertTrue(emitter.count() > 0);
            }

            if (def.slashArc() != null) {
                assertNotNull(def.slashArc().texture());
                assertTrue(def.slashArc().radius() > 0.0F);
                slashCount++;
            }
            if (def.beam() != null) {
                assertTrue(def.beam().width() > 0.0F);
                beamCount++;
            }
            if (def.shield() != null) {
                assertTrue(def.shield().fresnelPower() > 0.0F);
                shieldCount++;
            }
            if (def.afterimage() != null) {
                assertTrue(def.afterimage().maxGhosts() > 0);
                afterimageCount++;
            }
        }

        assertTrue(slashCount > 0, "Expected slash_arc recipes");
        assertTrue(beamCount > 0, "Expected beam recipes");
        assertTrue(shieldCount > 0, "Expected shield/shockwave recipes");
        assertTrue(afterimageCount >= 2, "Expected dodge & perfect-dodge afterimage recipes");
    }

    @Test
    void hexRgbParserHandlesHashPrefixAndFallbacks() {
        assertEquals(0xF4D584, VfxDefinition.parseHexRgb("#F4D584", 0));
        assertEquals(0x67E8F9, VfxDefinition.parseHexRgb("67E8F9", 0));
        assertEquals(0x123456, VfxDefinition.parseHexRgb("invalid", 0x123456));
    }
}
