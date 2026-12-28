package com.scryhat.equipment;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

import java.util.function.Supplier;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

public final class GildingBlock extends Block {
    public static final Identifier ID = Identifier.parse("scryhat_equipment:gilding_altar");
    public static final Identifier BAR = Identifier.parse("scryhat_equipment:gilding_bar");
    private static Supplier<MenuType<GildingMenu>> menu;

    public GildingBlock(Properties properties) {
        super(properties.strength(3.5F).sound(SoundType.ANVIL).noOcclusion());
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HORIZONTAL_FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(HORIZONTAL_FACING, rotation.rotate(state.getValue(HORIZONTAL_FACING)));
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(HORIZONTAL_FACING)));
    }

    public static void bind(Supplier<MenuType<GildingMenu>> factory) {
        if (menu != null) throw new IllegalStateException("Duplicate Gilding menu");
        menu = factory;
    }

    public static MenuType<GildingMenu> menu() { return menu.get(); }
    public static boolean isBar(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(BuiltInRegistries.ITEM.getValue(BAR)) || Equipment.extraBar(stack));
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                          Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            player.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
                    new GildingMenu(id, inventory, ContainerLevelAccess.create(level, pos)), Component.translatable(getDescriptionId())));
        }
        return InteractionResult.SUCCESS;
    }
}
