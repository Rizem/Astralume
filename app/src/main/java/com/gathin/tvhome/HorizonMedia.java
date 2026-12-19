package com.gathin.tvhome;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.Handler;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static com.gathin.tvhome.HorizonState.*;

/** Read only published Watch Next rows. Never replay extras, grants or foreign components. */
final class HorizonMedia {
    final Map<String,Intent> links=new HashMap<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static final Uri NEXT=Uri.parse("content://android.media.tv/watch_next_program");
    private int epoch;
    private long last;
    void stop(){epoch++;}
    void close(){stop();worker.shutdownNow();}
    void refresh(Context app,Handler h,HorizonCanvas ui,Runnable changed){
        long now=android.os.SystemClock.elapsedRealtime();
        if(last>0&&now-last<15000)return;
        final int ticket=++epoch;
        worker.execute(()->{
            ArrayList<Item> list=new ArrayList<>();
            Map<String,Intent> intents=new HashMap<>();
            Map<String,Bitmap> images=new HashMap<>();
            try(Cursor cursor=app.getContentResolver().query(NEXT,null,null,null,"last_engagement_time_utc_millis DESC")){
                if(cursor!=null)while(list.size()<4&&cursor.moveToNext()){
                    String pkg=value(cursor,"package_name"),title=value(cursor,"title"),uri=value(cursor,"intent_uri");
                    if(pkg.isEmpty()||title.isEmpty()||uri.isEmpty()||pkg.equals(app.getPackageName())||
                        !value(cursor,"watch_next_type").equals("0")||pkg.matches("(?i).*(factory|autotest).*"))continue;
                    try{
                        Uri data=Intent.parseUri(uri,Intent.URI_INTENT_SCHEME).getData();
                        if(data==null||data.getScheme()==null||"file".equals(data.getScheme()))continue;
                        Intent view=new Intent(Intent.ACTION_VIEW,data).setPackage(pkg);
                        if(view.resolveActivity(app.getPackageManager())==null)continue;
                        String key="watch:"+value(cursor,"_id"),poster="poster:"+key;
                        String label=app.getPackageManager().getApplicationLabel(app.getPackageManager().getApplicationInfo(pkg,0)).toString();
                        String season=value(cursor,"season_display_number"),episode=value(cursor,"episode_display_number");
                        if(!episode.isEmpty())label+="  ·  "+(season.isEmpty()?"":"S"+season)+"E"+episode;
                        long duration=number(cursor,"duration_millis"),position=number(cursor,"last_playback_position_millis");
                        if(duration>0&&position>=duration)continue;
                        if(duration>0&&position>=0)label+="  ·  "+((duration-position+59999)/60000)+" мин";
                        Item item=new Item(key,title,label,poster);
                        if(duration>0&&position>=0)item.progress=position/(float)duration;
                        list.add(item);intents.put(key,view);
                        Uri cover=Uri.parse(value(cursor,"poster_art_uri"));
                        if("content".equals(cover.getScheme())&&cover.getAuthority()!=null&&
                            app.getPackageManager().resolveContentProvider(cover.getAuthority(),0)!=null&&
                            pkg.equals(app.getPackageManager().resolveContentProvider(cover.getAuthority(),0).packageName)){
                            BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                            try(InputStream in=app.getContentResolver().openInputStream(cover)){BitmapFactory.decodeStream(in,null,o);}
                            if(o.outWidth>0&&o.outHeight>0&&o.outWidth<=8192&&o.outHeight<=8192){
                                o.inJustDecodeBounds=false;o.inSampleSize=1;
                                while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>800)o.inSampleSize*=2;
                                try(InputStream in=app.getContentResolver().openInputStream(cover)){
                                    images.put(poster,BitmapFactory.decodeStream(in,null,o));
                                }
                            }
                        }
                    }catch(Exception|OutOfMemoryError ignored){}
                }
            }catch(RuntimeException ignored){}
            h.post(()->{
                if(epoch!=ticket)return;
                last=now;links.clear();links.putAll(intents);images.forEach(ui::poster);
                ui.s.media.clear();ui.s.media.addAll(list);changed.run();
            });
        });
    }
    private static String value(Cursor c,String name){
        int i=c.getColumnIndex(name);return i<0||c.isNull(i)?"":c.getString(i);
    }
    private static long number(Cursor c,String name){
        try{return Long.parseLong(value(c,name));}catch(NumberFormatException e){return -1;}
    }
}
