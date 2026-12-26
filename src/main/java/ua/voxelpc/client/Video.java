package ua.voxelpc.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ua.voxelpc.*;

@Mod.EventBusSubscriber(modid=VoxelPC.ID, value=Dist.CLIENT, bus=Mod.EventBusSubscriber.Bus.MOD)
public final class Video implements BlockEntityRenderer<Computer> {
    static final ResourceLocation TEXTURE = new ResourceLocation("voxelpc","video/live");
    private static DynamicTexture texture;
    private static Rfb.Frame shown;
    private long recheck;
    private net.minecraft.core.BlockPos screen, base;

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(VoxelPC.PC.get(), context -> new Video());
    }

    static void clear() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
        texture=null; shown=null;
    }
    static Rfb.Frame frame(VirtualPC vm) {
        Rfb rfb = vm.display();
        Rfb.Frame frame = rfb == null ? null : rfb.frame();
        if (frame == null || frame == shown) return frame;
        int w = frame.width(), h = frame.height();
        if (texture == null || shown == null || shown.width() != w || shown.height() != h) {
            clear();
            texture = new DynamicTexture(w,h,false);
            Minecraft.getInstance().getTextureManager().register(TEXTURE,texture);
        }
        var pixels = texture.getPixels();
        if (pixels == null) return null;
        for (int y=0, i=0; y<h; y++) for (int x=0;x<w;x++,i++) {
            int c = frame.pixel(i);
            pixels.setPixelRGBA(x,y,(c & 0xff00ff00) | (c >>> 16 & 255) | ((c & 255) << 16));
        }
        texture.upload();
        shown=frame;
        return frame;
    }

    @Override public void render(Computer pc, float partial, PoseStack stack, MultiBufferSource source, int light, int overlay) {
        VirtualPC vm = Workstation.vm;
        if (vm==null || !vm.active() || !vm.id.equals(pc.id()) || pc.getLevel()==null
            || !pc.getBlockPos().equals(Workstation.location)) return;
        var level=pc.getLevel();
        var origin=pc.getBlockPos();
        if (Minecraft.getInstance().player == null || !origin.closerToCenterThan(Minecraft.getInstance().player.position(),18)) return;
        long now=level.getGameTime();
        if (!origin.equals(base) || now>=recheck || now<recheck-10) {
            recheck=now+10; base=origin;
            screen=Part.part(level,origin,VoxelPC.MONITOR.get());
        }
        if (screen==null) return;
        var state=level.getBlockState(screen);
        if (!state.is(VoxelPC.MONITOR.get())) return;
        var frame = frame(vm);
        if (frame==null) return;
        var offset=screen.subtract(origin);
        var direction=state.getValue(HorizontalDirectionalBlock.FACING);
        stack.pushPose();
        stack.translate(offset.getX()+0.5,offset.getY()+9.0/16,offset.getZ()+0.5);
        stack.mulPose(Axis.YP.rotationDegrees(-direction.toYRot()));
        stack.translate(0,0,0.377);
        var buffer=source.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        var pose=stack.last();
        vertex(buffer,pose,-.375f,-.25f,0,1);
        vertex(buffer,pose, .375f,-.25f,1,1);
        vertex(buffer,pose, .375f, .25f,1,0);
        vertex(buffer,pose,-.375f, .25f,0,0);
        stack.popPose();
    }
    private static void vertex(VertexConsumer b, PoseStack.Pose p, float x, float y, float u, float v) {
        b.vertex(p.pose(),x,y,0).color(255,255,255,255).uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(LightTexture.FULL_BRIGHT).normal(p.normal(),0,0,1).endVertex();
    }
}
