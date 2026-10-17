package mcr.astralcruse.mixin;

import mcr.murmol.feral.FeralFormManager;
import mcr.murmol.feral.FeralForms;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 乘黄形态的钓竿骑乘操控（类似原版骑猪）。
 * 骑手（乘客）手持胡萝卜钓竿骑乘乘黄玩家时：
 * - 屏蔽乘黄玩家自身的移动输入（被骑者不能自己控制）
 * - 用骑手视角驱动移动：乘黄沿骑手视线方向前进，骑手转头即转向；朝向同步到骑手。
 *
 * 实现上【不取消】原版 travel，只同步朝向 + 用 @ModifyVariable 把移动输入替换为
 * 固定前进向量，让原版 travel 完整执行 move + 摩擦——避免手动 moveRelative 只累加
 * 动量、不应用位移，导致取消骑乘后累积动量一次性爆发的 bug。
 * （1.21.1 无骑手输入同步 API，故采用"沿骑手视线固定前进"方案。）
 */
@Mixin(Player.class)
public abstract class FeralSteeredTravelMixin {

	// yBodyRot/yHeadRot/yRotO 均为 LivingEntity 的 public 字段，直接访问即可（不能用 @Shadow：不在 Player 上声明）

	@Inject(method = "travel", at = @At("HEAD"))
	private void astralCruse$steerHead(Vec3 movementInput, CallbackInfo ci) {
		Player self = (Player) (Object) this;
		if (FeralFormManager.getForm(self) != FeralForms.CHEN_HUANG)
			return;
		Player rider = findRider(self);
		if (rider == null || !holdsStick(rider))
			return;
		// 同步朝向到骑手（双端一致，客户端据此预测前进方向）
		self.setYRot(rider.getYRot());
		self.yRotO = self.getYRot();
		self.setXRot(rider.getXRot() * 0.5F);
		self.yBodyRot = self.getYRot();
		self.yHeadRot = self.getYRot();
	}

	/** 把 travel 的移动输入替换为固定前进向量（原版 travel 继续负责 move + 摩擦） */
	@ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
	private Vec3 astralCruse$steerInput(Vec3 movementInput) {
		Player self = (Player) (Object) this;
		if (FeralFormManager.getForm(self) != FeralForms.CHEN_HUANG)
			return movementInput;
		Player rider = findRider(self);
		if (rider == null || !holdsStick(rider))
			return movementInput;
		return new Vec3(0.0, 0.0, 1.0);
	}

	private static Player findRider(Player self) {
		for (var p : self.getPassengers())
			if (p instanceof Player rp)
				return rp;
		return null;
	}

	private static boolean holdsStick(Player rider) {
		return rider.getMainHandItem().is(Items.CARROT_ON_A_STICK)
				|| rider.getOffhandItem().is(Items.CARROT_ON_A_STICK);
	}
}
