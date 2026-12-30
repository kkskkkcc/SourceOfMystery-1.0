package com.sourceofmystery.client;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.joml.Vector3f;

/** Standalone rig regression. Compare 60 and 180 Hz at shared sample times. Run from the project root. */
public final class SoulRigCheck {
    private static final String[] MOVES={"cleave","slash_fast","thrust_fast","kick","taunt","ultimate","pant"};
    private static final int[] START={20,54,86,103,127,159,285};

    private static float[][] sample(DragonSoulMotion motion,int steps) {
        DragonSoulMotion.Player player=motion.new Player();
        DragonSoulPose rig=new DragonSoulPose();
        Vector3f point=new Vector3f();
        float[][] rows=new float[345*3][9];
        int action=-1;
        for(int frame=0;frame<345*steps;frame++){
            float t=frame/(float)steps;
            if(action+1<START.length && t>=START[action+1])action++;
            player.update(t,"stance",action<0?null:MOVES[action],action+1,action<0?0:START[action]);
            player.apply(rig);
            rig.solve(t);
            if(!rig.grip.isFinite() || !rig.axis.isFinite())throw new AssertionError(t);
            if(frame%(steps/3)!=0)continue;
            float[] row=rows[frame/(steps/3)];
            rig.joints.get("RightMantle3").transformPosition(34,3,19,point); row[0]=point.x;row[1]=point.y;row[2]=point.z;
            rig.joints.get("DragonTailEnd").transformPosition(-4,2,37,point); row[3]=point.x;row[4]=point.y;row[5]=point.z;
            row[6]=rig.grip.x;row[7]=rig.grip.y;row[8]=rig.grip.z;
            for(var joint:rig.joints.values())
                if(!joint.isFinite() || Math.abs(joint.determinant3x3()-1)>.001f)
                    throw new AssertionError("Non-rigid bone at "+t);
            float[] first=rig.motion.clone();
            player.apply(rig);
            if(!Arrays.equals(first,rig.motion))throw new AssertionError("Duplicate integration");
        }
        return rows;
    }

    public static void main(String[] args)throws Exception{
        try(var input=new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of("src/main/resources/assets/sourceofmystery/animations/entity/coralie.animation.bin"))))){
            var motion=new DragonSoulMotion(input);
            var low=sample(motion,3);
            var high=sample(motion,9);
            String[] labels={"mantle","tail","grip"};
            for(int j=0;j<9;j+=3){
                double peak=0,total=0;
                for(int i=0;i<low.length;i++){
                    double d=0;
                    for(int k=j;k<j+3;k++)d+=Math.pow(low[i][k]-high[i][k],2);
                    peak=Math.max(peak,Math.sqrt(d));total+=d;
                }
                String label=labels[j/3];
                System.out.printf("%s peak %.4f rms %.4f%n",label,peak,Math.sqrt(total/low.length));
                // The free tips can lag by a fraction of a model unit. The hand must stay locked.
                if(!(peak <= (j==6 ? .001 : .12)))throw new AssertionError("Frame-rate drift in "+label);
            }
        }
    }
}
