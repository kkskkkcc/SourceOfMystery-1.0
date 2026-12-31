package com.sourceofmystery.loot;

import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sourceofmystery.item.ModItems;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

import java.util.function.Supplier;

/** Ship and tower chests use the same loot table. Only one of the two cabin
 * sockets in minecraft:end_city/ship is eligible, regardless of opening order. */
public final class EndShipCoreModifier extends LootModifier {
    private static final BlockPos CORE_CHEST = new BlockPos(5, 4, 7);
    public static final Supplier<Codec<EndShipCoreModifier>> CODEC = Suppliers.memoize(() ->
            RecordCodecBuilder.create(instance -> codecStart(instance).apply(instance, EndShipCoreModifier::new)));

    private EndShipCoreModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        var level = context.getLevel();
        var origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null || level.dimension() != Level.END) return loot;
        var pos = BlockPos.containing(origin);
        if (!level.getBlockState(pos).is(Blocks.CHEST)) return loot;

        var start = level.structureManager().getStructureWithPieceAt(pos, BuiltinStructures.END_CITY);
        if (!start.isValid()) return loot;
        for (var piece : start.getPieces()) {
            if (!(piece instanceof EndCityPieces.EndCityPiece ship) || !ship.getBoundingBox().isInside(pos)) continue;
            var chest = ship.templatePosition().offset(
                    StructureTemplate.calculateRelativePosition(ship.placeSettings(), CORE_CHEST));
            if (!pos.equals(chest)) continue;
            if (!"ship".equals(ship.createTag(StructurePieceSerializationContext.fromLevel(level)).getString("Template"))) continue;
            if (loot.stream().noneMatch(stack -> stack.is(ModItems.CHAOS_CORE.get()))) {
                loot.add(new ItemStack(ModItems.CHAOS_CORE.get()));
            }
            break;
        }
        return loot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC.get();
    }
}
