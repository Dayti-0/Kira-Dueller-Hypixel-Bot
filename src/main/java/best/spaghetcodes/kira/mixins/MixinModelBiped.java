package best.spaghetcodes.kira.mixins;

import best.spaghetcodes.kira.core.OldSword;
import net.minecraft.client.model.ModelBiped;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Le bras des joueurs qui parent, pour {@link OldSword}. */
@Mixin(ModelBiped.class)
public class MixinModelBiped {

    /** Ce nombre, 30 degrés, ne sert dans cette méthode qu'au bras qui pare. */
    @ModifyConstant(method = "setRotationAngles", constant = @Constant(floatValue = -0.5235988F), require = 0)
    private float turnBlockingArm(float turn) {
        return OldSword.blockingArmTurn(turn);
    }

}
