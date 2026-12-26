package best.spaghetcodes.kira.mixins;

import best.spaghetcodes.kira.core.OldSword;
import net.minecraft.client.renderer.entity.layers.LayerHeldItem;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** L'épée des joueurs accroupis, pour {@link OldSword}. */
@Mixin(LayerHeldItem.class)
public class MixinLayerHeldItem {

    @Inject(
        method = "doRenderLayer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/ModelBiped;postRenderArm(F)V"),
        require = 0
    )
    private void lowerWithHand(
        EntityLivingBase holder, float limbSwing, float limbSwingAmount, float partialTicks, float age, float yaw, float pitch, float scale,
        CallbackInfo ci
    ) {
        OldSword.lowerWithHand(holder);
    }

    /** Ce nombre ne sert dans cette méthode qu'à descendre l'objet d'un joueur accroupi. */
    @ModifyConstant(method = "doRenderLayer", constant = @Constant(floatValue = 0.203125F), require = 0)
    private float dropAlongArm(
        float drop,
        EntityLivingBase holder, float limbSwing, float limbSwingAmount, float partialTicks, float age, float yaw, float pitch, float scale
    ) {
        return OldSword.dropAlongArm(holder, drop);
    }

}
