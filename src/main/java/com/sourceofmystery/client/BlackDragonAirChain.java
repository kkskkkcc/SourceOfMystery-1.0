package com.sourceofmystery.client;

import com.sourceofmystery.cinematic.BlackDragonTurn;
import com.sourceofmystery.client.BlackDragonRig.Bone;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static java.lang.Math.*;
import static com.sourceofmystery.cinematic.BlackDragonEntranceMotion.*;

/** Reconstruct the trailing chain from absolute tangents. Prime was bound
 * with a hooked tail. Adding the same local yaw at each joint leaves that
 * hook in the flight pose and rotates its bend plane with the banking chest. */
final class BlackDragonAirChain {
    private final Quaternionf[] inverse=new Quaternionf[BlackDragonTurn.LINKS];
    private final Quaternionf previous=new Quaternionf(),target=new Quaternionf();
    private final Quaternionf parent=new Quaternionf(),local=new Quaternionf(),pose=new Quaternionf();
    private final int root;
    private final Vector3f pivot=new Vector3f();

    BlackDragonAirChain(Bone[] bones,int tip){
        root=tip+1-inverse.length;
        for(int i=0;i<inverse.length;i++){
            Bone b=bones[root+i];
            Bone next=root+i<tip?bones[root+i+1]:null;
            float x=(next==null?-7.70f:next.x())-b.x();
            float y=(next==null?-17.02f:next.y())-b.y();
            float z=(next==null?-3.14f:next.z())-b.z();
            inverse[i]=new Quaternionf().rotationZ((float)atan2(y,x))
                    .rotateY((float)-atan2(z,hypot(x,y))).conjugate();
        }
    }

    void solve(Bone[] bones,BlackDragonTurn history,float partial,float clock,
               float pitch,float bank,float weight){
        solve(bones,history,partial,clock,pitch,bank,weight,false);
    }

    void entrance(Bone[] bones,float clock,float weight){
        solve(bones,null,0,clock,0,0,weight,true);
    }

    private void solve(Bone[] bones,BlackDragonTurn history,float partial,float clock,
                       float pitch,float bank,float weight,boolean entrance){
        if(weight<=0)return;
        bones[bones[root].parent()].mat().getNormalizedRotation(previous);
        parent.set(previous);
        for(int i=0;i<inverse.length;i++){
            Bone b=bones[root+i];
            float f=i/(float)(inverse.length-1);
            if(entrance){
                // In the bind basis +X is the nose and +Z is up. A trailing
                // link keeps its old inclination while the torso tips down.
                float side=tailYaw(clock,i);
                float lag=tailLag(clock,i);
                target.rotationY(-lag).rotateZ((float)PI+side).mul(inverse[i]);
            }else{
                float yaw=history==null?0:history.trailing(i,partial);
                float climb=history==null?0:history.slope(i,partial);
                // A broad balancing wave and a lighter return at the tip, delayed
                // along the tail. Keep pitch, yaw and axial twist independent.
                yaw+=(.036f+.205f*f)*sin(clock*.105f-i*.34f)+.094f*f*f*sin(clock*.164f-i*.51f);
                float drop=(float)(.29*exp(-i*.28)-.044+.072*sin(clock*.119-i*.39)
                        +.058*f*sin(clock*.18-i*.53));
                drop+=climb*(.68f-.22f*f);
                float twist=-bank*(.34f-.24f*f);
                target.rotationX(-bank).rotateY(pitch).rotateZ((float)PI+yaw)
                        .rotateY(drop).rotateX(twist).mul(inverse[i]);
            }
            if(weight==1){
                bones[b.parent()].mat().transformPosition(b.x(),b.y(),b.z(),pivot);
                b.mat().translation(pivot).rotate(target).translate(-b.x(),-b.y(),-b.z());
                continue;
            }
            // Blend parent-relative rotations, never endpoints. Even on
            // takeoff or a low strike the links retain their exact lengths.
            b.mat().getNormalizedRotation(pose);
            previous.conjugate().mul(pose);
            local.set(parent).conjugate().mul(target);
            parent.set(target);
            local.set(previous.slerp(local,weight)).normalize();
            previous.set(pose);
            b.mat().set(bones[b.parent()].mat()).translate(b.x(),b.y(),b.z())
                    .rotate(local).translate(-b.x(),-b.y(),-b.z());
        }
    }
}
