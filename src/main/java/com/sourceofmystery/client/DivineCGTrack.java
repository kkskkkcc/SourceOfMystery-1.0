package com.sourceofmystery.client;

import com.google.gson.*;
import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Authored story-time tracks with reusable sampling results. */
final class DivineCGTrack {
    private static final ResourceLocation RESOURCE=new ResourceLocation("sourceofmystery","cinematic/divine_ascension.json");
    private static final String[] PARTS={"head","body","rightArm","leftArm","rightLeg","leftLeg"};
    private static Frames body,camera;
    private static java.util.List<Cue> cues=java.util.List.of();
    private static boolean warned;
    private DivineCGTrack(){}
    static void load(){
        body=camera=null;cues=java.util.List.of();
        try(var reader=Minecraft.getInstance().getResourceManager().openAsReader(RESOURCE)){
            var root=JsonParser.parseReader(reader).getAsJsonObject();
            if(root.get("version").getAsInt()!=1 || root.get("rate").getAsFloat()!=20)throw new IllegalArgumentException("Unsupported track format");
            float start=root.get("start").getAsFloat(),end=root.get("end").getAsFloat();
            if(!Float.isFinite(start)||!Float.isFinite(end)||end<start)throw new IllegalArgumentException("Invalid track range");
            var parts=root.getAsJsonArray("parts");
            if(parts.size()!=PARTS.length)throw new IllegalArgumentException("Invalid parts");
            for(int i=0;i<PARTS.length;i++)if(!PARTS[i].equals(parts.get(i).getAsString()))throw new IllegalArgumentException("Invalid part order");
            // Optional trailing columns (leg lifts) follow the 5 root and 18 rotation columns.
            int bodyWidth=root.has("body_columns")?root.getAsJsonArray("body_columns").size():5+PARTS.length*3;
            if(bodyWidth<5+PARTS.length*3)throw new IllegalArgumentException("Invalid body columns");
            var parsedBody=new Frames(root.getAsJsonArray("body"),bodyWidth);
            var parsedCamera=new Frames(root.getAsJsonArray("camera"),8);
            var parsedCues=new java.util.ArrayList<Cue>();
            if(root.has("cues"))for(var element:root.getAsJsonArray("cues")){
                var row=element.getAsJsonArray();
                parsedCues.add(new Cue(row.get(0).getAsFloat(),row.get(1).getAsString(),row.get(2).getAsFloat()));
            }
            body=parsedBody;camera=parsedCamera;cues=java.util.List.copyOf(parsedCues);
        } catch(Exception ex){
            if(!warned){SourceOfMystery.LOGGER.warn("Cannot load divine ascension track; using formula fallback: {}",ex.toString());warned=true;}
        }
    }
    /** Sound cue at story time t; empty when the track has none. */
    record Cue(float time,String sound,float volume){}
    private static final java.util.List<Cue> FALLBACK=java.util.List.of(
            new Cue(4,"void",.6f), new Cue(5,"water",.8f),new Cue(5.6f,"wood",.8f),
            new Cue(6.2f,"fire",.8f),new Cue(6.8f,"earth",.8f),new Cue(7.4f,"metal",.8f),
            new Cue(8,"trial",.8f),new Cue(9.54f,"breakthrough",.8f),new Cue(10,"stairs",.72f),
            new Cue(12,"approach",.6f),new Cue(22.1f,"touch",.68f),new Cue(24.1f,"bestowal",.9f),
            new Cue(24.7f,"armor",.7f),new Cue(32.7f,"throne",.8f),new Cue(33.58f,"avatar",.85f));
    static java.util.List<Cue> cues(){return cues.isEmpty()?FALLBACK:cues;}
    static Sample body(float t){return body==null?null:body.sample(t);}
    static Sample camera(float t){return camera==null?null:camera.sample(t);}
    static final class Sample {
        final float[] values;
        Sample(int width){values=new float[width];}
    }
    private static final class Frames {
        final float[] data;
        final int width,count;
        final Sample result;
        Frames(JsonArray rows,int width){
            this.width=width;count=rows.size();result=new Sample(width);
            if(count==0)throw new IllegalArgumentException("Empty track");
            data=new float[count*width];
            for(int i=0;i<count;i++){
                var row=rows.get(i).getAsJsonArray();
                if(row.size()!=width)throw new IllegalArgumentException("Invalid frame width");
                for(int j=0;j<width;j++){
                    float value=row.get(j).getAsFloat();
                    if(!Float.isFinite(value))throw new IllegalArgumentException("Non-finite frame value");
                    data[i*width+j]=value;
                }
                if(i>0&&data[i*width]<data[(i-1)*width])throw new IllegalArgumentException("Unordered frames");
            }
        }
        Sample sample(float t){
            // Upper bound selects the last duplicate exactly at a camera cut.
            int lo=0,hi=count;
            while(lo<hi){int mid=(lo+hi)>>>1;if(data[mid*width]<=t)lo=mid+1;else hi=mid;}
            int a=Math.max(0,lo-1)*width,b=Math.min(count-1,lo)*width;
            float span=data[b]-data[a],u=t<data[0]||span<=0?0:Math.min(1,(t-data[a])/span);
            for(int j=0;j<width;j++)result.values[j]=data[a+j]+(data[b+j]-data[a+j])*u;
            return result;
        }
    }
}
