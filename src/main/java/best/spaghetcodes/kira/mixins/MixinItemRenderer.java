package best.spaghetcodes.kira.mixins;

import best.spaghetcodes.kira.core.OldSword;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Donne à {@link OldSword} la main sur le dessin de l'épée.
 *
 * Si un autre mod a déjà changé ce code, l'épée reste comme il l'a voulue : `require = 0` évite alors
 * d'empêcher le jeu de démarrer pour une animation.
 */
@Mixin(ItemRenderer.class)
public class MixinItemRenderer {

    @Shadow
    private ItemStack itemToRender;

    @Unique
    private float kira$partialTicks;

    @Inject(method = "renderItemInFirstPerson", at = @At("HEAD"), require = 0)
    private void rememberMoment(float partialTicks, CallbackInfo ci) {
        this.kira$partialTicks = partialTicks;
    }

    @ModifyArg(
        method = "renderItemInFirstPerson",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemRenderer;transformFirstPersonItem(FF)V"),
        index = 1,
        require = 0
    )
    private float keepSwinging(float swing) {
        return OldSword.swing(this.itemToRender, swing, this.kira$partialTicks);
    }

    @Inject(
        method = "renderItem",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderItemModelForEntity(Lnet/minecraft/item/ItemStack;Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;)V"
        ),
        require = 0
    )
    private void placeSword(EntityLivingBase holder, ItemStack stack, ItemCameraTransforms.TransformType view, CallbackInfo ci) {
        OldSword.place(holder, stack, view);
    }

}
