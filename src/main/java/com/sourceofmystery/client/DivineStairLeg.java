package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/** Two connected strips of the original skin. Positions are in model pixels, Y down. */
final class DivineStairLeg {
    private DivineStairLeg() {}

    static void draw(PoseStack.Pose pose, VertexConsumer out, ModelPart leg, ModelPart pants,
                     ModelPart accessory, boolean right, boolean leggings) {
        // The track specifies the lowest corner of a rigid foot. Preserve that
        // contact as the flat sole, and keep the upper edge fixed to the pelvis.
        float z=12*Mth.sin(leg.xRot);
        float y=leg.y+12*Mth.cos(leg.xRot)+Math.abs(z)/6;
        float drop=y-12;
        float reach=(float)Math.hypot(drop,z);
        // Forward solution of a two-link chain. Soften knee extension for
        // the last few pixels of a stride; keep a connected seam in deep flexion.
        float bend=Math.min(4.8f,Mth.sqrt(Math.max(0,36-.25f*reach*reach)));
        // The trailing shin stays behind the riser until the sole clears it.
        bend*=1-.82f*Mth.clamp(z/4,0,1);
        float kz=.5f*z-bend*drop/reach;
        float ky=Mth.clamp(12+.5f*drop+bend*z/reach,12+.23f*drop,y-.26f*drop);
        if(leggings){
            // Third-party leggings are one rigid part, shared with the boots.
            // Fit that part to the hip / ankle line without pushing it into the shirt.
            accessory.y=12;
            accessory.xRot=(float)Math.atan2(z,drop);
            accessory.yScale=reach/12;
            ky=12+.5f*drop;
            kz=.5f*z;
        }else{
            accessory.xRot=0;
            accessory.z=z;
            accessory.y=y-12;
        }
        strip(pose,out,leg.x,ky,kz,y,z,right?0:16,right?16:48,0);
        if(pants.visible)strip(pose,out,leg.x,ky,kz,y,z,0,right?32:48,.25f);
        leg.visible=pants.visible=false;
    }

    private static void strip(PoseStack.Pose p, VertexConsumer out, float x, float ky, float kz,
                              float y, float z, int u, int v, float expand) {
        float r=2+expand;
        section(p,out,x,r,12-expand,0,ky,kz,u,v+4);
        section(p,out,x,r,ky,kz,y+expand,z,u,v+10);
        for(int face=0;face<2;face++){
            float cy=face==0?12-expand:y+expand, cz=face==0?0:z;
            for(int i=0;i<4;i++){
                int k=face==0?i:3-i;
                int dx=k==0||k==3?-1:1,dz=k<2?-1:1;
                vertex(p,out,x+dx*r,cy,cz+dz*r,u+6+4*face+2*dx,v+2+2*dz,0,face==0?-1:1,0);
            }
        }
    }

    // The knee cross section belongs to both halves, so bending never opens
    // a gap. Follow the standard 64x64 leg and outer trousers UV rectangles.
    private static void section(PoseStack.Pose p,VertexConsumer out,float x,float r,
                                float y0,float z0,float y1,float z1,int u,int v){
        float len=(float)Math.hypot(y1-y0,z1-z0);
        for(int face=0;face<4;face++){
            int nx=face==0?-1:face==2?1:0, nz=face==1?-1:face==3?1:0;
            float x0=x+(nx+nz)*r,x1=x+(nx-nz)*r;
            float back=(nz-nx)*r,front=(nz+nx)*r;
            float ny=-nz*(z1-z0)/len,normalZ=nz*(y1-y0)/len;
            int s=u+4*face;
            vertex(p,out,x0,y0,z0+back,s,v,nx,ny,normalZ);
            vertex(p,out,x0,y1,z1+back,s,v+6,nx,ny,normalZ);
            vertex(p,out,x1,y1,z1+front,s+4,v+6,nx,ny,normalZ);
            vertex(p,out,x1,y0,z0+front,s+4,v,nx,ny,normalZ);
        }
    }

    private static void vertex(PoseStack.Pose p,VertexConsumer out,float x,float y,float z,
                               int u,int v,float nx,float ny,float nz){
        out.vertex(p.pose(),x/16,y/16,z/16).color(255,255,255,255).uv(u/64f,v/64f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(p.normal(),nx,ny,nz).endVertex();
    }
}
