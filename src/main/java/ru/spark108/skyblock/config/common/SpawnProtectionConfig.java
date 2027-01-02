package ru.spark108.skyblock.config.common;

import net.minecraft.resources.ResourceLocation;
import org.moddingx.libx.config.Config;
import org.moddingx.libx.config.validate.IntRange;
import org.moddingx.libx.util.data.ResourceList;

public final class SpawnProtectionConfig {
    private SpawnProtectionConfig() {}

    @Config("Защищать весь отдельный мир спауна. Обход для операторов и ru.spark108.skyblock.spawn.bypass.")
    public static boolean enabled = true;

    @Config("Только для общего мира с островами. Радиус вокруг чанка спауна. 0 отключает зону, 1 даёт один чанк, 2 даёт 3×3.")
    @IntRange(min = 0)
    public static int sharedRadiusInChunks = 3;

    @Config("Запретить разрушение блоков и действия левой кнопкой мыши.")
    public static boolean blockBreaking = true;

    @Config("Запретить установку блоков и изменение поверхности инструментами.")
    public static boolean blockPlacement = true;

    @Config("Запретить использование блоков, кроме разрешённых в allowedBlocks.")
    public static boolean blockBlockUse = true;

    @Config("Запретить использование предметов в обеих руках, кроме разрешённых в allowedItems.")
    public static boolean blockItemUse = true;

    @Config("Запретить взаимодействие с существами, рамками и стойками, кроме разрешённых в allowedEntities.")
    public static boolean blockEntityUse = true;

    @Config("Разрешённые блоки для взаимодействия. Список не даёт права ставить или ломать блоки.")
    public static ResourceList allowedBlocks = new ResourceList(true, list -> {
        list.simple(ResourceLocation.parse("gravestone:gravestone"));
        list.simple(ResourceLocation.parse("tombstone:grave_simple"));
    });

    @Config("Разрешённые предметы. Запреты строительства и разлива жидкостей проверяются отдельно.")
    public static ResourceList allowedItems = new ResourceList(true, list ->
            list.simple(ResourceLocation.parse("tombstone:grave_key")));

    @Config("Разрешённые типы сущностей для взаимодействия.")
    public static ResourceList allowedEntities = new ResourceList(true, list ->
            list.simple(ResourceLocation.parse("corpse:corpse")));

    @Config("Запретить разлив и сбор жидкостей, их растекание и образование блоков.")
    public static boolean blockFluids = true;

    @Config("Запретить работу поршней, в том числе втягивание блоков.")
    public static boolean blockPistons = true;

    @Config("Отключить раздатчики, выбрасыватели, воронки, автокрафтеры, автоматических игроков и падение блоков. Для плит и растяжек учитывается allowedBlocks.")
    public static boolean blockAutomation = true;

    @Config("Остановить распространение огня и поджог от лавы.")
    public static boolean blockFire = true;

    @Config("Запретить взрывы на спауне и защитить блоки от взрывов снаружи.")
    public static boolean blockExplosions = true;

    @Config("Запретить разрушение мира мобами и вытаптывание грядок.")
    public static boolean blockMobGriefing = true;

    @Config("Остановить рост культур.")
    public static boolean blockCropGrowth = true;

    @Config("Запретить применение костной муки.")
    public static boolean blockBonemeal = true;

    @Config("Отключить естественное появление существ, патрули и подкрепления. Не влияет на команды и спавнеры.")
    public static boolean blockNaturalSpawns = true;

    @Config("Защитить от атак и обычного урона, включая PvP. Команда /kill сохраняет действие.")
    public static boolean blockDamage = true;

    @Config("Поддерживать полный запас еды и насыщения.")
    public static boolean preventHunger = true;

    @Config("Раз в секунду восстанавливать здоровье и воздух, тушить игрока.")
    public static boolean restoreHealth = true;

    @Config("Запретить личные приваты и пользовательскую загрузку чанков через Open Parties and Claims. Серверные приваты сохраняются.")
    public static boolean blockClaims = true;
}
