package ru.custommusic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import ru.custommusic.CustomMusic;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

/** Renders the existing three-dimensional item model on the front hip, following torso animations. */
final class CuriosBeltRenderer implements ICurioRenderer {
    static void register(){CuriosRendererRegistry.register(CustomMusic.PORTABLE_MUSIC_PLAYER.get(),CuriosBeltRenderer::new);}
    @Override public <T extends LivingEntity,M extends EntityModel<T>> void render(ItemStack stack,SlotContext context,
            PoseStack pose,RenderLayerParent<T,M> parent,MultiBufferSource buffers,int light,
            float limbSwing,float limbSwingAmount,float partialTick,float ageInTicks,float headYaw,float headPitch){
        if(!(context.entity() instanceof Player)||!"belt".equals(context.identifier())||!context.visible()
                ||!(parent.getModel() instanceof HumanoidModel<?> humanoid))return;
        pose.pushPose();
        try{
            humanoid.body.translateAndRotate(pose);
            // Body coordinates use pixels/16 and +Y downward; the item is upright after this flip.
            float side=(context.index()&1)==0?-1f:1f;
            pose.translate(side*3.2f/16f,10.2f/16f,-3.6f/16f);
            pose.mulPose(Axis.XP.rotationDegrees(180));
            pose.scale(.39f,.39f,.39f);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack,ItemDisplayContext.FIXED,light,
                OverlayTexture.NO_OVERLAY,pose,buffers,context.entity().level(),0);
        }finally{pose.popPose();}
    }
}
