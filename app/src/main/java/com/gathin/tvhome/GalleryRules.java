package com.gathin.tvhome;

import java.util.*;

/** Persistent references are opaque IDs, never paths or provider URIs. */
final class GalleryRules {
    static final int LIMIT=12, MAX_BYTES=20*1024*1024;
    static final String INDEX="pictures.ids", HOME="pictures.home", IDLE="pictures.idle";
    static boolean valid(String id){
        if(id==null||id.length()!=32)return false;
        for(int i=0;i<id.length();i++){
            char c=id.charAt(i);
            if(!(c>='0'&&c<='9'||c>='a'&&c<='f'))return false;
        }
        return true;
    }
    static ArrayList<String> parse(String raw){
        ArrayList<String> result=new ArrayList<>();
        for(String id:raw.split(",")){
            if(valid(id)&&!result.contains(id))result.add(id);
            if(result.size()==LIMIT)break;
        }
        return result;
    }
    static int sample(int w,int h,String mime){
        if(!("image/jpeg".equals(mime)||"image/png".equals(mime)||"image/webp".equals(mime))
                ||w<16||h<16||w>16384||h>16384||(long)w*h>64000000L)return 0;
        int scale=1;
        while((long)(w/scale)*(h/scale)>3800000L||Math.max(w,h)/scale>4096)scale*=2;
        return scale;
    }
    private GalleryRules(){}
}
