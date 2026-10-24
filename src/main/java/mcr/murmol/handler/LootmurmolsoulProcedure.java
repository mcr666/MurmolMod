package mcr.murmol.handler;

import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;

import mcr.murmol.init.MurmolModBiomes;
import mcr.murmol.init.MurmolModItems;

import javax.annotation.Nullable;

/**
 * 实体死亡时概率掉落「迷失的残魂」。
 * 触发条件：① 死于幻星感染群系（原行为）；② 击杀者主手武器带「搜魂者」附魔。
 */
@EventBusSubscriber
public class LootmurmolsoulProcedure {
	@SubscribeEvent
	public static void onEntityDeath(LivingDeathEvent event) {
		if (event.getEntity() == null)
			return;
		Level world = event.getEntity().level();
		double x = event.getEntity().getX();
		double y = event.getEntity().getY();
		double z = event.getEntity().getZ();
		boolean inAstralBiome = world.getBiome(BlockPos.containing(x, y, z)).is(MurmolModBiomes.ASTRAL_INFECTION_BIOME);
		if (inAstralBiome || hasSoulSeeker(event.getSource().getEntity()))
			execute(world, x, y, z);
	}

	public static void execute(LevelAccessor world, double x, double y, double z) {
		// 25% 概率在死亡处掉落一颗迷失的残魂
		if (Mth.nextInt(RandomSource.create(), 0, 100) < 25) {
			if (world instanceof ServerLevel _level) {
				ItemEntity entityToSpawn = new ItemEntity(_level, x, y, z, new ItemStack(MurmolModItems.MURMOL_SOUL.get()));
				entityToSpawn.setPickUpDelay(10);
				_level.addFreshEntity(entityToSpawn);
			}
		}
	}

	/** 击杀者主手武器是否带「搜魂者」附魔 */
	private static boolean hasSoulSeeker(@Nullable Entity source) {
		if (!(source instanceof LivingEntity attacker))
			return false;
		var key = ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.parse("murmol:soul_seeker"));
		Holder<Enchantment> holder = attacker.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key).orElse(null);
		if (holder == null)
			return false;
		return attacker.getMainHandItem().getEnchantmentLevel(holder) > 0;
	}
}
