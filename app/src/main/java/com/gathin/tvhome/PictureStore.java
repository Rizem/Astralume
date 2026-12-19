package com.gathin.tvhome;

import android.content.*;
import android.graphics.*;
import android.media.ExifInterface;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** One private copy per picture. A cancelled or bad import cannot replace an active image. */
final class PictureStore {
    static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private static File dir(Context c){return new File(c.getFilesDir(),"pictures");}
    private static File file(Context c,String id) throws IOException{
        if(!GalleryRules.valid(id))throw new IOException("Bad picture ID");
        return new File(dir(c),id+".jpg");
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("atmosphere",Context.MODE_PRIVATE);}
    static Bitmap read(Context c,String id,boolean thumb)throws IOException{
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inSampleSize=thumb?8:1;
        return BitmapFactory.decodeFile(file(c,id).getPath(),o);
    }
    private static Bitmap normalize(File f)throws IOException{
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getPath(),opts);
        int sample=GalleryRules.sample(opts.outWidth,opts.outHeight,opts.outMimeType);
        if(sample==0)throw new IOException("Unsupported image");
        int rotation=1;
        try{rotation=new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);}
        catch(IOException ignored){ /* Older releases do not read WebP metadata. */ }
        opts.inSampleSize=sample;opts.inJustDecodeBounds=false;
        Bitmap src=BitmapFactory.decodeFile(f.getPath(),opts);
        if(src==null)throw new IOException("Invalid picture");
        try{
            int w=src.getWidth(),h=src.getHeight();
            Bitmap dst=Bitmap.createBitmap(1280,720,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(dst);canvas.drawColor(0xff070d19);
            boolean swap=rotation>=5&&rotation<=8;
            float fill=Math.max(1280f/(swap?h:w),720f/(swap?w:h));
            canvas.translate(640,360);canvas.scale(fill,fill);
            switch(rotation){
                case 2:canvas.scale(-1,1);break;
                case 3:canvas.rotate(180);break;
                case 4:canvas.scale(1,-1);break;
                case 5:canvas.rotate(90);canvas.scale(1,-1);break;
                case 6:canvas.rotate(90);break;
                case 7:canvas.rotate(90);canvas.scale(-1,1);break;
                case 8:canvas.rotate(-90);break;
                default:break;
            }
            canvas.drawBitmap(src,-w/2f,-h/2f,new Paint(Paint.FILTER_BITMAP_FLAG));
            return dst;
        }finally{src.recycle();}
    }
    static String add(Context c,InputStream in,boolean dryRun)throws IOException{
        if(in==null)throw new IOException("No data");
        File d=dir(c);
        if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Storage");
        File staging=File.createTempFile("incoming-",".tmp",d);
        try{
            try(OutputStream out=new FileOutputStream(staging)){
                byte[] buf=new byte[32768];int n,total=0;
                while((n=in.read(buf))!=-1){
                    total+=n;
                    if(total>GalleryRules.MAX_BYTES)throw new IOException("Too large");
                    out.write(buf,0,n);
                }
            }
            Bitmap picture=normalize(staging);
            try(FileOutputStream out=new FileOutputStream(staging)){
                if(!picture.compress(Bitmap.CompressFormat.JPEG,93,out))throw new IOException("Encode");
                out.getFD().sync();
            }finally{picture.recycle();}
            if(dryRun){
                Bitmap test=BitmapFactory.decodeFile(staging.getPath());
                if(test==null||test.getWidth()!=1280||test.getHeight()!=720)throw new IOException("Decode");
                test.recycle();return "checked";
            }
            return publish(c,staging);
        }finally{if(staging.exists())staging.delete();}
    }
    private static synchronized String publish(Context c,File staging)throws IOException{
        SharedPreferences p=prefs(c);
        ArrayList<String> ids=GalleryRules.parse(p.getString(GalleryRules.INDEX,""));
        if(ids.size()>=GalleryRules.LIMIT)return "full";
        String id=UUID.randomUUID().toString().replace("-","");
        File destination=file(c,id);
        if(!staging.renameTo(destination))throw new IOException("Move");
        ids.add(0,id);
        if(!p.edit().putString(GalleryRules.INDEX,String.join(",",ids)).commit())throw new IOException("Index");
        return "added";
    }
    static synchronized void remove(Context c,String id)throws IOException{
        SharedPreferences p=prefs(c);
        ArrayList<String> ids=GalleryRules.parse(p.getString(GalleryRules.INDEX,""));
        if(!ids.remove(id))return;
        File f=file(c,id);
        if(f.exists()&&!f.delete())throw new IOException("Delete");
        SharedPreferences.Editor edit=p.edit();
        for(String key:new String[]{GalleryRules.HOME,GalleryRules.IDLE})
            if(id.equals(p.getString(key,"")))edit.remove(key);
        edit.putString(GalleryRules.INDEX,String.join(",",ids)).apply();
    }
    private PictureStore(){}
}
