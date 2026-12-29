package com.sourceofmystery.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.HashMap;
import java.util.Map;

/** Retarget animation channels in model space. All pivots in this file are in sixteenths. */
final class DragonSoulPose {
    private static final float D=(float)Math.PI/180;
    private final Map<String,Vector3f> tracks=new HashMap<>();
    final Map<String,Matrix4f> joints=new HashMap<>();
    private final Matrix4f identity=new Matrix4f();
    float slide,gripOffset;
    final Matrix4f spear=new Matrix4f();
    final Vector3f grip=new Vector3f(),axis=new Vector3f();
    private final Vector3f point=new Vector3f();

    private final org.joml.Quaternionf swing=new org.joml.Quaternionf(),full=new org.joml.Quaternionf();
    private final Vector3f humerus=new Vector3f(),direction=new Vector3f();
    private final Vector3f zero=new Vector3f();
    private final Vector3f palmAxis=new Vector3f(),upVector=new Vector3f();
    private final org.joml.Quaternionf correction=new org.joml.Quaternionf();
    private static final float GRIP_X=11.435f,GRIP_Y=23.54f,GRIP_Z=.925f;
    void channel(String name,float x,float y,float z){
        tracks.computeIfAbsent(name,key->new Vector3f()).set(x/D,y/D,z/D);
    }
    private Vector3f angle(String name){return tracks.getOrDefault(name,zero);}
    private static float clamp(float x,float lo,float hi){return Math.max(lo,Math.min(hi,x));}
    private static float smooth(float v){float u=clamp(v,0,1);return u*u*(3-2*u);}
    private Matrix4f bind(String key,Matrix4f parent,float x,float y,float z,float rx,float ry,float rz){
        return joints.computeIfAbsent(key,k->new Matrix4f()).set(parent).translate(x,y,z)
                .rotateZYX(rz*D,ry*D,rx*D).translate(-x,-y,-z);
    }
    // Finger pivots in the bind space of the skinned hands, thumb to little finger.
    private static final float[][] KNUCKLES={
            {-10.94988f,24.50904f,0.49570f},
            {-11.08734f,23.97723f,-0.05470f},
            {-11.41934f,23.56735f,-0.27633f},
            {-11.98008f,23.82320f,0.42284f},
            {-12.48879f,23.39826f,0.47973f},
            {-12.85906f,23.09859f,0.52148f},
            {-12.03046f,23.87498f,0.83833f},
            {-12.58049f,23.41134f,0.85400f},
            {-13.00497f,23.06360f,0.86584f},
            {-11.93377f,23.86224f,1.26050f},
            {-12.49634f,23.45213f,1.26387f},
            {-12.97804f,23.12410f,1.24942f},
            {-11.71202f,23.85791f,1.56197f},
            {-12.12568f,23.53225f,1.58772f},
            {-12.45020f,23.29156f,1.58259f},
            {10.94987f,24.50907f,0.49570f},
            {11.08732f,23.97725f,-0.05470f},
            {11.41933f,23.56738f,-0.27633f},
            {11.98007f,23.82324f,0.42284f},
            {12.48878f,23.39828f,0.47973f},
            {12.85905f,23.09861f,0.52148f},
            {12.03044f,23.87501f,0.83833f},
            {12.58048f,23.41136f,0.85399f},
            {13.00497f,23.06365f,0.86583f},
            {11.93376f,23.86228f,1.26050f},
            {12.49633f,23.45217f,1.26386f},
            {12.97803f,23.12412f,1.24941f},
            {11.71201f,23.85794f,1.56197f},
            {12.12567f,23.53227f,1.58771f},
            {12.45020f,23.29159f,1.58259f}};
    private static final String[] DIGITS=new String[30];
    static {for(int i=0;i<30;i++)DIGITS[i]="Digit"+(77+i);}
    private static final float[] CURL={58,76,43};
    private void fingers(boolean right,Matrix4f palm,float curl){
        int start=right?15:0;
        float s=right?1:-1;
        for(int i=0;i<15;i+=3){
            Matrix4f parent=palm;
            for(int j=0;j<3;j++){
                int k=start+i+j;
                float[] p=KNUCKLES[k];
                // The left forearm auxiliary channel articulates the index for a beckon.
                float flex=!right && i==3 ? clamp(curl+angle("LeftForeArm").y/90,0,1) : curl;
                float bend=flex*CURL[j]*(.91f+i*.008f);
                parent=bind(DIGITS[k],parent,p[0],p[1],p[2],i==0?-curl*14:0,
                        i==0?-s*curl*19:0,-s*(i==0?curl*12:bend));
            }
        }
    }
    // On the way out of the back carry, clear the hip before turning the point forward.
    private static float drawArc(float u){
        return 16*u*u*(1-u)*(1-u);
    }
    private void limb(boolean right,Matrix4f chest,Matrix4f hips){
        int s=right?1:-1;
        String arm=right?"RightArm":"LeftArm",fore=right?"RightForeArm":"LeftForeArm";
        String upper=right?"RightLeg":"LeftLeg",lower=right?"RightLowerLeg":"LeftLowerLeg";
        var a=angle(arm);
        float lift=clamp(a.x,-39,109);
        // Lift in the scapular plane. Above shoulder level, roll alone would drive the hand into the face.
        float up=smooth((lift-38)/67);
        // Forearm Z encodes the back-carry blend. Keep the elbow clear of the
        // mantle during the last part of the draw as the palm rolls forward.
        float carry=right?clamp(-angle(fore).z/80,0,1):0;
        float clearance=33*drawArc(carry)+16*smooth(carry*11)*smooth((24-80*carry)/15);
        float spread=clamp(a.z*s+clearance,14,60);
        float yaw=-s*clamp(10+up*16+a.y*s,-26,40);
        float roll=s*spread*(1-up*.94f);
        // PMX bind pose is abducted 52.9 degrees. Resolve flexion in the arm's
        // local plane before mapping the original surface to the posed chain.
        float rest=-s*48.5f;
        var shoulder=joints.computeIfAbsent(arm,k->new Matrix4f()).set(chest)
                .translate(s*(2.72f-.11f*up),31.0f-.37f*up,.64f+.06f*up)
                .rotateZYX(roll*D,yaw*D,lift*D).rotateZ(rest*D)
                .translate(-s*2.411f,-30.978f,-.712f);
        float bend=clamp(angle(fore).x,3,100);
        var forearm=joints.computeIfAbsent(fore,k->new Matrix4f()).set(shoulder)
                .translate(s*6.732f,27.710f,1.007f)
                .rotateZ(-rest*D).rotateX(bend*D).rotateZ(rest*D)
                .translate(-s*6.732f,-27.710f,-1.007f);
        // Supination belongs on the elbow-wrist axis, not in the wrist joint.
        if(right){
            float twist=-104*smooth((carry-.17f)/.58f)+21*smooth((carry-.75f)*4);
            if(twist!=0)forearm.translate(6.732f,27.710f,1.007f)
                    .rotate(twist*D,direction.set(3.81f,-2.896f,-.156f).normalize())
                    .translate(-6.732f,-27.710f,-1.007f);
        }
        // Keep the elbow and palm in the action plane, but remove most axial
        // roll at the socket. The distal transition returns it along the humerus.
        humerus.set(s*4.321f,-3.268f,.295f).normalize();
        full.rotationZYX(roll*D,yaw*D,lift*D).rotateZ(rest*D);
        full.transform(humerus,direction);
        swing.rotationTo(humerus,direction).slerp(full,.16f);
        shoulder.set(chest).translate(s*(2.72f-.11f*up),31.0f-.37f*up,.64f+.06f*up)
                .rotate(swing).translate(-s*2.411f,-30.978f,-.712f);
        String palm=right?"RightHand":"LeftHand";
        var wrist=angle(palm);
        var hand=bind(palm,forearm,s*10.542f,24.814f,.851f,clamp(wrist.x,-16,16),0,clamp(wrist.z,-16,16));
        float closure=clamp(wrist.y/90,0,1);
        if(right)alignSpear(hand,closure,carry);
        fingers(right,hand,closure);
        var h=angle(upper);
        var thigh=bind(upper,hips,s*1.68f,21.85f,-.24f,clamp(h.x,-17,96),clamp(h.y,-12,12),s*clamp(h.z*s,-8,17));
        var shin=bind(lower,thigh,s*1.63f,12.44f,-.12f,clamp(angle(lower).x,-108,-1),0,0);
        String ankle=right?"RightFoot":"LeftFoot";
        bind(ankle,shin,s*1.51f,2.72f,.68f,clamp(angle(ankle).x,-28,16),0,clamp(angle(ankle).z,-8,8));
    }
    private static float wave(float phase,float amplitude){return amplitude*(float)Math.sin(phase);}
    void solve(float time){solve(time,0,0,0);}
    void solve(float time,float gaze,float nod,float tiltHead){
        var a=angle("AllBody");var u=angle("UpBody");var v=angle("UpperBody");var h=angle("Head");
        float tilt=clamp(a.x,-19,31);
        identity.rotationY(angle("Facing").y*D);
        var hips=bind("DownBody",identity,0,21.85f,-.24f,tilt,clamp(a.y,-17,17),clamp(a.z,-9,9));
        float twist=clamp(u.y+v.y,-51,51);
        var spine=bind("Waist",hips,0,23.7f,-.24f,clamp(u.x,-6,6),twist*.43f,clamp(u.z,-5,5));
        var chest=bind("UpperBody",spine,0,26.35f,-.32f,clamp(v.x,-8,8),twist*.57f,clamp(v.z,-7,7));
        var head=bind("Head",chest,0,33.58f,.39f,clamp(h.x+nod,-20,28),clamp(h.y+gaze,-35,35),clamp(h.z+tiltHead,-10,10));
        // Hair and mantle follow the spine, decoupled from large head turns.
        bind("LongHair",chest,0,35,2,-5+clamp(angle("LongHair").x*.22f,-6,5),h.y*.16f,h.z*.12f);
        bind("Cape",chest,0,30,1.3f,-7f+2*(float)Math.sin(time*.11f),-twist*.84f,0);
        for(int s=-1;s<=1;s+=2){
            String name=s>0?"fly":"fly2";var wing=angle(name);
            float stroke=clamp(wing.z*s,-11,23);
            var base=bind(name,chest,s*4.87f,30.88f,2.47f,clamp(wing.x,-6,7),s*clamp(wing.y*s,-18,-12),s*stroke);
            bind(s>0?"WingR":"WingL",base,s*13.5f,37.4f,5.2f,0,-s*4,s*(stroke*.17f+2*(float)Math.sin(time*.14f-.7f)));
        }
        // Travelling bend in pelvis space. Keep phase across action changes,
        // with the heavy root leading and the tip trailing in two planes.
        float phase=time*.061f;
        float lift=time*.092f;
        var tail=bind("DragonTailDetail",hips,0,23.25f,1.38f,
                -tilt*.1f-8+wave(lift,1.1f),clamp(angle("DragonTailDetail").y+wave(phase,2.6f),-10,10),0);
        tail=bind("DragonTailMid",tail,-.4f,15.4f,13.4f,
                wave(lift-.96f,2.1f),clamp(angle("DragonTailMid").y*.63f+wave(phase-.91f,5),-15,15),0);
        tail=bind("DragonTailTip",tail,-7.28f,5.9f,20.7f,
                -3+wave(lift-1.9f,3.6f),clamp(angle("DragonTailTip").y*.52f+wave(phase-1.84f,8),-18,18),0);
        bind("DragonTailEnd",tail,-3.61f,2.4f,32.4f,
                -1+wave(lift-2.94f,5),clamp(angle("DragonTailEnd").y*.43f+wave(phase-2.9f,12),-22,22),0);
        limb(true,chest,hips);limb(false,chest,hips);
    }

    // Centre line of the tunnel between the folded phalanges. The little
    // finger sits slightly higher and closer to the wrist than the index.
    private static Vector3f gripAxis(Matrix4f hand, Vector3f v){
        return hand.transformDirection(-.149f,.112f,.98246f,v).normalize();
    }
    private void alignSpear(Matrix4f hand,float closure,float carry){
        var a=angle("longspear");
        float sweep=smooth((1-carry)*6)*smooth((carry-.18f)*2);
        float pitch=(a.x-65*drawArc(carry))*D,arc=(a.y-60*sweep-5*smooth(carry*12)*smooth((.24f-carry)*7))*D;
        float sn=(float)Math.sin(pitch),cs=(float)Math.cos(pitch);
        float sa=(float)Math.sin(arc),ca=(float)Math.cos(arc);
        axis.set(-sn*sa,cs,sn*ca);
        identity.transformDirection(axis);
        gripAxis(hand,palmAxis);
        float delta=(float)Math.acos(clamp(palmAxis.dot(axis),-1,1));
        // Respect wrist limits. The shaft follows the resulting fist exactly,
        // including during blends. Never redirect the spear through the fingers.
        if(delta>1.e-5f){
            float amount=Math.min(1,43*D/delta)*smooth(closure*1.25f);
            swing.rotationTo(palmAxis,axis);
            correction.identity().slerp(swing,amount);
            hand.transformPosition(10.542f,24.814f,.851f,point);
            hand.translateLocal(-point.x,-point.y,-point.z).rotateLocal(correction).translateLocal(point);
        }
        gripAxis(hand,axis);
        hand.transformPosition(GRIP_X,GRIP_Y,GRIP_Z,grip);
        // Keep the legacy spear transform separate. The optional shaft extends
        // from -36.25 to +10.25 in bind space, so +13 centres it in the palm.
        gripOffset=clamp(angle("RightForeArm").y-13*smooth(carry*16)*smooth((.35f-carry)*5),0,13);
        slide=13.75f;
        hand.transformDirection(.61f,.79f,0,upVector);
        spear.translation(grip).rotateTowards(axis,upVector).rotateZ(a.z*D)
                .translate(0,0,-slide).scale(.51f,.51f,.75f)
                .translate(-4.5f,-20.5f,0);
    }
    static void world(Matrix4f root, Matrix4f local,Matrix4f out){
        root.mul(local,out);
        out.m30((out.m30()-root.m30())*.0625f+root.m30());
        out.m31((out.m31()-root.m31())*.0625f+root.m31());
        out.m32((out.m32()-root.m32())*.0625f+root.m32());
    }
}