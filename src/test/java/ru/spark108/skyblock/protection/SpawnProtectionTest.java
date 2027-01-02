package ru.spark108.skyblock.protection;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobSpawnType;
import org.junit.jupiter.api.Test;
import org.moddingx.libx.config.Config;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;

import java.lang.reflect.Modifier;
import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SpawnProtectionTest {
    private static final ResourceLocation HUB = ResourceLocation.parse("spark108_skyblock:spawn");
    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");
    private static final ResourceLocation ISLAND = ResourceLocation.parse("spark108_skyblock:0123456789abcdef0123456789abcdef_main");

    @Test
    void protectionFlagsArePublicConfigurableAndEnabledByDefault() throws ReflectiveOperationException {
        for (String key : List.of("enabled", "blockFluids", "blockPistons", "blockFire", "blockAutomation",
                "blockClaims", "blockDamage", "preventHunger", "blockNaturalSpawns", "blockBreaking",
                "blockPlacement", "blockItemUse", "blockBlockUse", "blockEntityUse", "blockExplosions",
                "blockMobGriefing", "restoreHealth", "blockCropGrowth", "blockBonemeal")) {
            var field = SpawnProtectionConfig.class.getField(key);
            assertTrue(field.isAnnotationPresent(Config.class), key);
            assertTrue(Modifier.isStatic(field.getModifiers()), key);
            assertFalse(Modifier.isFinal(field.getModifiers()), key);
            assertTrue(field.getBoolean(null), key);
        }
    }

    @Test
    void separateWorldsProtectOnlyTheExactHubDimension() {
        assertTrue(SpawnProtection.active(HUB, true, OVERWORLD));
        assertFalse(SpawnProtection.active(OVERWORLD, true, OVERWORLD));
        assertFalse(SpawnProtection.active(ISLAND, true, OVERWORLD));
        assertFalse(SpawnProtection.active(ResourceLocation.parse("other:spawn"), true, OVERWORLD));
        assertFalse(SpawnProtection.active(ResourceLocation.parse("spark108_skyblock:spawn_nether"), true, OVERWORLD));
    }

    @Test
    void zeroSharedRadiusLeavesDedicatedHubProtected() {
        int radius = SpawnProtectionConfig.sharedRadiusInChunks;
        try {
            SpawnProtectionConfig.sharedRadiusInChunks = 0;
            assertTrue(SpawnProtection.active(HUB, true, OVERWORLD));
            assertFalse(SpawnProtection.inSharedArea(0, 0, 0, 0, SpawnProtectionConfig.sharedRadiusInChunks));
        } finally {
            SpawnProtectionConfig.sharedRadiusInChunks = radius;
        }
    }

    @Test
    void sharedWorldsProtectOnlyTheConfiguredDimension() {
        var configured = ResourceLocation.parse("example:custom_lobby");
        assertTrue(SpawnProtection.active(OVERWORLD, false, OVERWORLD));
        assertTrue(SpawnProtection.active(ResourceLocation.parse("example:custom_lobby"), false, configured));
        assertFalse(SpawnProtection.active(OVERWORLD, false, configured));
        assertFalse(SpawnProtection.active(HUB, false, configured));
        assertFalse(SpawnProtection.active(ISLAND, false, configured));
    }

    @Test
    void disablingProtectionTurnsOffBothModes() {
        boolean enabled = SpawnProtectionConfig.enabled;
        try {
            SpawnProtectionConfig.enabled = false;
            assertFalse(SpawnProtection.active(HUB, true, OVERWORLD));
            assertFalse(SpawnProtection.active(OVERWORLD, false, OVERWORLD));
        } finally {
            SpawnProtectionConfig.enabled = enabled;
        }
    }

    @Test
    void sharedAreaUsesTheActualCenterAndAnExclusiveRadiusOnBothChunkAxes() {
        assertFalse(SpawnProtection.inSharedArea(-19, 8, -19, 8, 0));
        assertTrue(SpawnProtection.inSharedArea(-19, 8, -19, 8, 1));
        assertFalse(SpawnProtection.inSharedArea(-19, 9, -19, 8, 1));
        assertTrue(SpawnProtection.inSharedArea(-21, 10, -19, 8, 3));
        assertTrue(SpawnProtection.inSharedArea(-17, 6, -19, 8, 3));
        assertFalse(SpawnProtection.inSharedArea(-22, 8, -19, 8, 3));
        assertFalse(SpawnProtection.inSharedArea(-16, 8, -19, 8, 3));
        assertFalse(SpawnProtection.inSharedArea(-19, 5, -19, 8, 3));
        assertFalse(SpawnProtection.inSharedArea(-19, 11, -19, 8, 3));
        assertFalse(SpawnProtection.inSharedArea(0, 0, -19, 8, 3));
    }

    @Test
    void onlyRealPlayersWithOperatorOrExplicitPermissionCanBypass() {
        assertFalse(SpawnProtection.bypass(null));
        assertFalse(SpawnProtection.bypass(false, false, false));
        assertTrue(SpawnProtection.bypass(false, true, false));
        assertTrue(SpawnProtection.bypass(false, false, true));
        assertTrue(SpawnProtection.bypass(false, true, true));
        assertFalse(SpawnProtection.bypass(true, false, false));
        assertFalse(SpawnProtection.bypass(true, true, false));
        assertFalse(SpawnProtection.bypass(true, false, true));
        assertFalse(SpawnProtection.bypass(true, true, true));
    }

    @Test
    void naturalSpawnIncludesWorldEventsButExcludesSpawnersCommandsAndPlayerActions() {
        var automatic = EnumSet.of(MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION, MobSpawnType.PATROL,
                MobSpawnType.REINFORCEMENT, MobSpawnType.JOCKEY, MobSpawnType.EVENT, MobSpawnType.STRUCTURE);
        for (MobSpawnType type : MobSpawnType.values()) {
            assertEquals(automatic.contains(type), SpawnProtection.naturalSpawn(type), type.name());
        }
    }

    @Test
    void blockAndItemRulesRespectBypassAndTheirOwnExceptions() {
        assertTrue(SpawnProtection.denyBlockUse(false, false));
        assertTrue(SpawnProtection.denyItemUse(false, false));
        assertFalse(SpawnProtection.denyBlockUse(true, false));
        assertFalse(SpawnProtection.denyItemUse(true, false));
        assertFalse(SpawnProtection.denyBlockUse(false, true));
        assertFalse(SpawnProtection.denyItemUse(false, true));
    }

    @Test
    void rightClickingABlockAndUsingAHeldItemCanBeDisabledIndependently() {
        boolean blocks = SpawnProtectionConfig.blockBlockUse;
        boolean items = SpawnProtectionConfig.blockItemUse;
        try {
            SpawnProtectionConfig.blockBlockUse = false;
            SpawnProtectionConfig.blockItemUse = true;
            assertFalse(SpawnProtection.denyBlockUse(false, false));
            assertTrue(SpawnProtection.denyItemUse(false, false));

            SpawnProtectionConfig.blockBlockUse = true;
            SpawnProtectionConfig.blockItemUse = false;
            assertTrue(SpawnProtection.denyBlockUse(false, false));
            assertFalse(SpawnProtection.denyItemUse(false, false));
        } finally {
            SpawnProtectionConfig.blockBlockUse = blocks;
            SpawnProtectionConfig.blockItemUse = items;
        }
    }
}
