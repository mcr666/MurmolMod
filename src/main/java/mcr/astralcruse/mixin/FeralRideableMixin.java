package mcr.astralcruse.mixin;

import mcr.murmol.feral.FeralFormManager;
import mcr.murmol.feral.FeralForms;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 乘黄形态可被真实骑乘。
 * canAddPassenger 与 getPassengerAttachmentPoint 均定义在 Entity（Player 未覆写），
 * 因此以 Entity 为目标，仅对乘黄形态的玩家生效。
 */
@Mixin(Entity.class)
public abstract class FeralRideableMixin {

	/** 骑手挂点高度（格）：乘黄背高约 0.95，略高于四足背部避免陷入地面 */
	private static final double CHEN_HUANG_RIDE_OFFSET = 0.95D;
	/** 骑手挂点水平后移（格）：沿载具后方（本地 +Z）偏移 0.6，让骑手坐在背部偏尾 */
	private static final double CHEN_HUANG_RIDE_BACK = 0.6D;

	/** 乘黄形态的玩家允许被骑乘（载具侧：接受乘客） */
	@Inject(method = "canAddPassenger", at = @At("HEAD"), cancellable = true)
	private void astralCruse$allowRide(Entity passenger, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Player player
				&& FeralFormManager.getForm(player) == FeralForms.CHEN_HUANG) {
			cir.setReturnValue(true);
		}
	}

	/** 乘黄形态时骑手挂在背部偏尾而非头部（高度 0.95，水平后移 0.6） */
	@Inject(method = "getPassengerAttachmentPoint", at = @At("RETURN"), cancellable = true)
	private void astralCruse$rideOffset(Entity passenger, EntityDimensions dimensions, float scale,
			CallbackInfoReturnable<Vec3> cir) {
		if ((Object) this instanceof Player player
				&& FeralFormManager.getForm(player) == FeralForms.CHEN_HUANG) {
			cir.setReturnValue(new Vec3(0.0D, CHEN_HUANG_RIDE_OFFSET, CHEN_HUANG_RIDE_BACK));
		}
	}
}
