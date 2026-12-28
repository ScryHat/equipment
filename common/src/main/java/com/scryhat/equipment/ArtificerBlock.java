package com.scryhat.equipment;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.CANDLES;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

public final class ArtificerBlock extends Block {
    public static final Identifier ID = Identifier.parse("scryhat_equipment:artificer_table");
    static final EnumProperty<Wax> COLOR = EnumProperty.create("candle_color", Wax.class);
    private static final VoxelShape TABLE = Shapes.or(
            column(12, 0, 1), column(10, 1, 2), column(6, 2, 5), column(10, 5, 6),
            column(14, 6, 8), column(16, 8, 9));
    private static final VoxelShape NORTH = Shapes.or(TABLE,
            box(6, 9, 10, 14, 11, 16), box(13, 9, 7, 16, 12, 10));
    // Wick tips in north-facing model pixels, indexed by candle count minus one.
    private static final int[][][] WICKS = {
            {{3, 16, 12}},
            {{1, 15, 12}, {5, 16, 13}},
            {{3, 13, 10}, {1, 15, 12}, {4, 16, 13}},
            {{2, 13, 11}, {5, 15, 11}, {1, 15, 14}, {4, 16, 14}}
    };
    private static final List<Map<Direction, VoxelShape>> OUTLINES = Arrays.stream(WICKS).map(cluster -> {
        VoxelShape outline = NORTH;
        for (var wick : cluster) {
            outline = Shapes.or(outline, box(wick[0] - 1, 9, wick[2] - 1, wick[0] + 1, wick[1], wick[2] + 1));
        }
        return Shapes.rotateHorizontal(outline);
    }).toList();
    private static Supplier<MenuType<ArtificerMenu>> menu;

    enum Wax implements StringRepresentable {
        PLAIN(Items.CANDLE), WHITE, ORANGE, MAGENTA, LIGHT_BLUE, YELLOW, LIME, PINK, GRAY,
        LIGHT_GRAY, CYAN, PURPLE, BLUE, BROWN, GREEN, RED, BLACK;

        final Item item;
        Wax(Item item) { this.item = item; }
        Wax() { item = Items.DYED_CANDLE.pick(DyeColor.valueOf(name())); }
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

        static Wax of(ItemStack stack) {
            if (!stack.isEmpty()) for (var wax : COLOR.getPossibleValues()) if (stack.is(wax.item)) return wax;
            return null;
        }
    }

    public ArtificerBlock(Properties properties) {
        super(properties.strength(2.5F).sound(SoundType.WOOD).noOcclusion()
                .lightLevel(state -> state.getValue(CANDLES) * CandleBlock.LIGHT_PER_CANDLE));
        registerDefaultState(defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH)
                .setValue(COLOR, Wax.PLAIN).setValue(CANDLES, 1));
    }

    public static void bind(Supplier<MenuType<ArtificerMenu>> factory) {
        if (menu != null) throw new IllegalStateException("Duplicate Artificer menu");
        menu = factory;
    }

    public static MenuType<ArtificerMenu> menu() { return menu.get(); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HORIZONTAL_FACING, COLOR, CANDLES);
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

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINES.get(state.getValue(CANDLES) - 1).get(state.getValue(HORIZONTAL_FACING));
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return TABLE;
    }

    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                    Player player, InteractionHand hand, BlockHitResult hit) {
        // Resolve both hands once on the main-hand pass, before vanilla tries the normal menu.
        if (hand == InteractionHand.OFF_HAND) return InteractionResult.CONSUME;
        var incoming = Wax.of(stack);
        if (incoming == null) {
            stack = player.getOffhandItem();
            incoming = Wax.of(stack);
        }
        if (incoming == null) return InteractionResult.TRY_WITH_EMPTY_HAND;
        var previous = state.getValue(COLOR);
        int count = state.getValue(CANDLES);
        if (!player.mayBuild() || player.isSpectator() || incoming == previous && count == CandleBlock.MAX_CANDLES) {
            return InteractionResult.CONSUME;
        }
        if (!level.isClientSide()) {
            var next = state.setValue(COLOR, incoming).setValue(CANDLES, incoming == previous ? count + 1 : 1);
            if (level.getBlockState(pos) != state || !level.setBlockAndUpdate(pos, next)) return InteractionResult.CONSUME;
            if (!player.hasInfiniteMaterials()) {
                stack.shrink(1);
                if (incoming != previous) player.getInventory().placeItemBackInInventory(new ItemStack(previous.item, count), false);
            }
            level.playSound(null, pos, SoundEvents.CANDLE_PLACE, SoundSource.BLOCKS, 1, 1);
            level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
        }
        return InteractionResult.SUCCESS;
    }

    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        Direction facing = state.getValue(HORIZONTAL_FACING);
        for (var wick : WICKS[state.getValue(CANDLES) - 1]) {
            double right = (8 - wick[0]) / 16.0;
            double forward = (8 - wick[2]) / 16.0;
            double x = pos.getX() + .5 + facing.getStepX() * forward + facing.getStepZ() * right;
            double z = pos.getZ() + .5 + facing.getStepZ() * forward - facing.getStepX() * right;
            double y = pos.getY() + (wick[1] + 1) / 16.0;
            level.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, 0, 0, 0);
            if (random.nextFloat() < .3f) level.addParticle(ParticleTypes.SMOKE, x, y, z, 0, 0, 0);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            player.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
                    new ArtificerMenu(id, inventory, ContainerLevelAccess.create(level, pos)), Component.translatable(getDescriptionId())));
        }
        return InteractionResult.SUCCESS;
    }
}
