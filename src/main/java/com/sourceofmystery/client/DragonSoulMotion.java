package com.sourceofmystery.client;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Dense local poses in model degrees. A fresh action inherits the outgoing
 * pose and its velocity, even if a different transition is in progress. */
final class DragonSoulMotion {
    private final String[] bones;
    private final Map<String,float[][]> clips=new HashMap<>();
    private final Map<String,float[][]> slopes=new HashMap<>();
    private final int width;
    private final int facing;
    private final float[] durationScale;

    DragonSoulMotion(DataInputStream in) throws IOException {
        if(in.readInt()!=0x534D3031)throw new IOException("Unknown soul animation table");
        int n=in.readUnsignedShort(),count=in.readUnsignedShort();
        if(n<1 || n>64 || (count!=25 && count!=26))throw new IOException("Invalid soul animation table");
        bones=new String[n];
        width=n*3;
        durationScale=new float[n];
        for(int i=0;i<n;i++){
            String name=bones[i]=in.readUTF();
            durationScale[i]=name.startsWith("DragonTail")?1.32f:
                    name.startsWith("fly")||name.equals("LongHair")?1.18f:
                    name.equals("Head")?.72f:
                    name.equals("AllBody")||name.equals("Root")?.87f:
                    name.endsWith("Hand")||name.endsWith("Foot")||name.equals("longspear")?1.08f:1;
        }
        facing=java.util.Arrays.asList(bones).indexOf("Facing")*3+1;
        if(!bones[0].equals("Root"))throw new IOException("Missing soul root");
        for(int i=0;i<count;i++){
            String key=in.readUTF();
            int length=in.readUnsignedShort();
            if(length<1||length>400)throw new IOException("Invalid soul clip "+key);
            float[][] frames=new float[length+1][width];
            for(float[] frame:frames)for(int j=0;j<width;j++)frame[j]=in.readFloat();
            clips.put(key,frames);
        }
        // Bake monotone slopes once. Preserve contact keys without overshooting
        // the keyed joint limits, including at the seam of a repeated clip.
        clips.forEach((name,frames)->{
            int end=frames.length-1;
            float[][] m=new float[end+1][width];
            boolean loop=java.util.Arrays.equals(frames[0],frames[end]);
            float[][] cycle=clips.get("ult_flurry");
            for(int i=0;i<=end;i++){
                float[] left=i>0?frames[i-1]:loop?frames[end-1]:null;
                float[] right=i<end?frames[i+1]:loop?frames[1]:null;
                if(i==0 && name.equals("ult_flurry")){
                    float[][] intro=clips.get("ult_start");
                    left=intro[intro.length-2];
                }
                if(i==end && name.equals("ult_flurry"))right=clips.get("ult_finish")[1];
                if(i==0 && name.equals("ult_finish"))left=cycle[cycle.length-2];
                if(i==end && name.equals("ult_start"))right=cycle[1];
                for(int j=0;j<width;j++){
                    float a=left==null?0:frames[i][j]-left[j];
                    float b=right==null?0:right[j]-frames[i][j];
                    // The endpoint belongs to the next transition. Braking every
                    // bone to zero here gives even a continuous combo a visible hitch.
                    if(right==null && i>=2){
                        float prev=frames[i-1][j]-frames[i-2][j];
                        m[i][j]=a*prev>0?Math.copySign(Math.min(Math.abs(a),Math.abs(prev)),a):0;
                    }else m[i][j]=a*b>0?2*a*b/(a+b):0;
                }
            }
            slopes.put(name,m);
        });
    }

    final class Player {
        final SoulInertia inertia=new SoulInertia();
        private final float[] from=new float[width],speed=new float[width];
        final float[] pose=new float[width];
        private final float[] earlier=new float[width];
        private float start,blendStart,duration,previous=-1000;
        private String key;
        private int serial;
        private boolean looping;
        private float[] entry;

        private void sample(float time,float[] out){
            float t=Math.max(0,time-start);
            String part=key;
            if("ultimate".equals(key)){
                if(t<10)part="ult_start";
                else if(t<110){part="ult_flurry";t-=10;}
                else{part="ult_finish";t-=110;}
            }
            float[][] f=clips.get(part);
            int end=f.length-1;
            t=looping?t%end:Math.min(t,end);
            int i=Math.min((int)t,end-1);
            float u=t-i,age=Math.max(0,time-blendStart);
            float[][] m=slopes.get(part);
            float smooth=u*u*(3-2*u),a=u*(1-u)*(1-u),b=u*u*(1-u);
            for(int j=0;j<width;j++){
                float target=f[i][j]+smooth*(f[i+1][j]-f[i][j])+a*m[i][j]-b*m[i+1][j];
                float span=duration*durationScale[j/3];
                if(age>=span){out[j]=target;continue;}
                // Match the departure velocity and fade both residual velocity and
                // acceleration to zero at the join. Never retime a contact frame.
                float x=age/span,back=1-x;
                float fade=back*back*back;
                // For attacks, decay only the mismatch at entry. Fading against
                // a moving target first damps the wind-up, then whips the arm
                // forward to catch up. Loop changes preserve their authored draw.
                float offset=from[j]-(entry!=null?entry[j]:target);
                out[j]=target+fade*((1+x*(3+6*x))*offset+age*(1+3*x)*speed[j]);
            }
        }

        void update(float now,String base,String action,int revision,float triggeredAt){
            boolean ultimate="ultimate".equals(action);
            float[][] act=clips.get(action);
            int length=ultimate?126:act==null?0:act.length-1;
            boolean active=length>0 && now-triggeredAt<length;
            // Older local resource packs do not have the open-hand loop.
            String next=active?action:clips.containsKey(base)?base:"stance";
            boolean reset=key==null||now<previous-.01f||now-previous>15;
            if(reset||!next.equals(key)||active&&serial!=revision){
                float change=now;
                if(!reset){
                    if(active)change=Math.max(previous,Math.min(now,triggeredAt));
                    else if(!looping)change=Math.max(previous,Math.min(now,triggeredAt+length));
                    sample(change,pose);
                    sample(change-.0625f,earlier);
                    for(int i=0;i<width;i++){
                        from[i]=i==facing?pose[i]-360*Math.round(pose[i]/360):pose[i];
                        float limit=i<3?.68f:i==facing?24:10;
                        speed[i]=Math.max(-limit,Math.min(limit,16*(pose[i]-earlier[i])));
                    }
                }
                boolean changeGuard=looping && !active && (("hover".equals(key) && "stance".equals(next))
                        || ("stance".equals(key) && "hover".equals(next)));
                duration=reset?0:changeGuard?16:!active?(looping?7:9):
                        next.equals("slash_fast")?4.6f:next.endsWith("_fast")?2.85f:next.equals("thrust")?3.8f:
                        next.equals("teleport_arrive")||next.equals("spear_catch")?2.5f:
                        next.equals("pant")?6:next.equals("taunt")?4.5f:3.6f;
                blendStart=change;
                start=active?triggeredAt:0;
                looping=!active;
                serial=revision;
                key=next;
                boolean attackEntry=active && !reset && !"hover".equals(base) && change==triggeredAt
                        && !next.startsWith("teleport_") && !next.equals("spear_catch");
                entry=attackEntry?clips.get(ultimate?"ult_start":key)[0]:null;
            }
            previous=now;
            sample(now,pose);
        }

        void apply(DragonSoulPose rig){
            float d=(float)Math.PI/180;
            for(int i=1,j=3;i<bones.length;i++,j+=3)
                rig.channel(bones[i],pose[j]*d,pose[j+1]*d,pose[j+2]*d);
            rig.follow(inertia,previous,-pose[0],pose[1],-pose[2]);
        }
    }
}