package ru.spark108.skyblock.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.world.item.DispensibleContainerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ru.spark108.skyblock.config.common.SpawnProtectionConfig;
import ru.spark108.skyblock.protection.SpawnProtection;

@Mixin(DispenserBlock.class)
abstract class SpawnDispenserItemMixin {
    // When automation is enabled an empty bucket still calls BucketPickup directly, bypassing BucketItem.use.
    @WrapOperation(method = "dispenseFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/dispenser/DispenseItemBehavior;dispense(Lnet/minecraft/core/dispenser/BlockSource;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack spark108$beforeUse(DispenseItemBehavior behavior, BlockSource source, ItemStack stack,
                                        Operation<ItemStack> original) {
        if (SpawnProtectionConfig.blockFluids && stack.getItem() instanceof DispensibleContainerItem
                || SpawnProtectionConfig.blockBonemeal && stack.is(Items.BONE_MEAL)
                || SpawnProtectionConfig.blockFire && (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE))) {
            BlockPos target = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
            if (SpawnProtection.active(source.level(), target)) return stack;
        }
        return original.call(behavior, source, stack);
    }
}
