package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.view.View;
import android.widget.FrameLayout;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static com.gathin.tvhome.HorizonState.*;

/** The compositor keeps independent display lists for static artwork, line, status and interaction. */
final class HorizonCanvas extends HorizonScene {
    final FrameLayout root;
    final View[] layers=new View[7];
    private static final int LOWER=6;
    private int dockFrames,lowerFrames,logoDraws,logoMisses,glassMisses,steps,interruptions;
    void report(){
        android.util.Log.i("HorizonPerf","steps="+steps+" interrupted="+interruptions+
            " dockFrames="+dockFrames+" lowerFrames="+lowerFrames+" logos="+logoDraws+
            " missing="+logoMisses+" fallback="+glassMisses);
    }
    private final Context app;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Typeface light=Typeface.create("sans-serif-light",Typeface.NORMAL);
    private final RectF area=new RectF();
    private final Path crop=new Path();
    private final LruCache<Integer,PorterDuffColorFilter> filters=new LruCache<>(18){
        @Override protected PorterDuffColorFilter create(Integer c){return new PorterDuffColorFilter(c,PorterDuff.Mode.SRC_IN);}
    };
    private final LruCache<String,Bitmap> marks=new LruCache<>(6*1024*1024){
        @Override protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}
    };
    private Bitmap wallpaper,idleArt;
    private String idleKey="";
    private String current="",wanted="";
    private final Set<String> pending=new HashSet<>(),missing=new HashSet<>();
    private final ExecutorService decode=Executors.newSingleThreadExecutor();
    private final ValueAnimator[] anim=new ValueAnimator[5];
    private Canvas canvas;
    private BitmapShader surface;
    private final LinearGradient beam=new LinearGradient(-320,0,320,0,
        new int[]{0x00ffffff,0x60ffffff,0xffffffff,0x60ffffff,0x00ffffff},
        new float[]{0,.25f,.5f,.75f,1},Shader.TileMode.CLAMP);
    private final Matrix position=new Matrix();
    @Override void reflection(float x,float y,float height,int color){
        if(surface==null)return;
        position.setTranslate(x/2,0);
        beam.setLocalMatrix(position);
        brush.setShader(new ComposeShader(surface,beam,PorterDuff.Mode.SRC_IN));
        brush.setColor(Color.WHITE);brush.setColorFilter(filters.get(color));
        canvas.save();canvas.translate(0,y);canvas.scale(2,height/HorizonLight.H);
        canvas.drawRect(Math.max(0,x/2-320),0,Math.min(HorizonLight.W,x/2+320),HorizonLight.H,brush);
        canvas.restore();brush.setShader(null);brush.setColorFilter(null);
    }
    private static Bitmap material(Bitmap src,boolean astra){
        int w=HorizonLight.W,h=HorizonLight.H;
        Bitmap small=Bitmap.createScaledBitmap(src,w,h,true);
        int[] pixels=new int[w*h];
        small.getPixels(pixels,0,w,0,0,w,h);
        if(small!=src)small.recycle();
        Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ALPHA_8);
        result.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(HorizonLight.material(pixels,astra)));
        return result;
    }
    private float step;
    private int lastDock;
    private boolean alive=true,visible;
    HorizonCanvas(Context c,HorizonState state){
        super(state);app=c.getApplicationContext();
        root=new FrameLayout(c);root.setBackgroundColor(0xff071316);root.setFocusable(true);root.setFocusableInTouchMode(true);
        for(int n=0;n<layers.length;n++){
            final int id=n;
            layers[n]=new View(c){
                @Override protected void onDraw(Canvas board){
                    board.save();
                    board.scale(getWidth()/1920f,getHeight()/1080f);
                    canvas=board;
                    switch(id){
                        case 0:
                            if(!s.ambient&&!s.cinema)board.clipRect(0,0,1920,900);
                            wall();break;
                        case 1:top();break;
                        case 2:header();break;
                        case 3:dockFrames++;appsRow();break;
                        case LOWER:lowerFrames++;lowerRows();break;
                        case 4:drawer();break;
                        case 5:line(step);break;
                        default:break;
                    }
                    canvas=null;board.restore();
                }
            };
            root.addView(layers[n],n==LOWER?4:-1,new FrameLayout.LayoutParams(-1,-1));
        }
    }
    // One background scrim instead of overlapping full-screen night and readability passes.
    private final LinearGradient day=new LinearGradient(0,0,0,900,
        new int[]{0x90010911,0x21010911,0x2a041015,0xff071316},
        new float[]{0,325f/900,420f/900,1},Shader.TileMode.CLAMP);
    private final LinearGradient night=new LinearGradient(0,0,0,900,
        new int[]{0xae020a13,0x5c030714,0x63040a18,0xff071316},
        new float[]{0,325f/900,420f/900,1},Shader.TileMode.CLAMP);
    private static LinearGradient sky(boolean dim){
        return new LinearGradient(0,0,0,900,
            new int[]{0xff050a17,0xff050a17,dim?0x22050a17:0x00050a17,
                dim?0x22070d19:0x00070d19,0xff070d19},
            new float[]{0,118f/900,295f/900,360f/900,1},Shader.TileMode.CLAMP);
    }
    private final LinearGradient skyDay=sky(false),skyNight=sky(true);
    @Override void underlay(){ /* root provides the fallback behind the opaque wallpaper */ }
    @Override void scrim(){
        if(s.ambient){super.scrim();return;}
        brush.setStyle(Paint.Style.FILL);brush.setColor(Color.WHITE);
        boolean dim=s.phase==4&&s.quality!=2;
        brush.setShader(!s.customHome()&&s.theme==ASTRA?(dim?skyNight:skyDay):(dim?night:day));
        canvas.drawRect(0,0,1920,1080,brush);
        brush.setShader(null);
    }
    void redraw(int... ids){
        if(!visible)return;
        if(ids.length==0){for(View v:layers)v.invalidate();}
        else for(int n:ids){layers[n].invalidate();if(n==3)layers[LOWER].invalidate();}
    }
    void visible(boolean value){
        visible=value;
        if(!value){
            for(ValueAnimator a:anim)if(a!=null)a.cancel();
            moveFraction=1;s.animatingDock=false;s.focus=s.reveal=1;s.pressed=false;s.launch=-1;
            for(View view:layers){view.animate().cancel();view.setAlpha(1);}
        }else {syncLight(true);redraw();}
    }
    void trim(){if(!visible){idleArt=null;surface=null;wallpaper=null;current="";marks.evictAll();skins.evictAll();epoch++;Arrays.fill(lenses,null);nextLens=0;
        Arrays.fill(dockLenses,null);Arrays.fill(logos,null);Arrays.fill(logoKeys,null);warmed.clear();}}
    void close(){alive=false;visible(false);decode.shutdownNow();trim();}
    void animate(int id,int duration,java.util.function.Consumer<Float> frame){
        if(anim[id]!=null)anim[id].cancel();
        if(duration==0||!visible||!ValueAnimator.areAnimatorsEnabled()){frame.accept(1f);return;}
        ValueAnimator a=ValueAnimator.ofFloat(0f,1f);
        anim[id]=a;a.setDuration(duration);
        a.setInterpolator(new android.view.animation.DecelerateInterpolator());
        a.addUpdateListener(v->frame.accept((Float)v.getAnimatedValue()));
        a.start();
    }
    private boolean skyActive;
    void syncLight(boolean immediate){
        if(skyActive!=(!s.customHome()&&s.theme==ASTRA)){
            skyActive=!s.customHome()&&s.theme==ASTRA;
            root.setBackgroundColor(skyActive?0xff070d19:0xff071316);
        }
        if(!s.light.aim(s)&&!immediate)return;
        int duration=immediate||s.quality==2?0:s.duration(s.quality==0?FADE:285);
        animate(0,duration,v->{
            s.light.at(v);
            redraw(0,5);
        });
    }
    void change(boolean panel){change(panel,false);}
    void change(boolean panel,boolean acrossDock){
        if(!panel&&!s.library&&s.row==1){
            steps++;if(s.animatingDock)interruptions++;
        }
        syncLight(false);
        moveFrom=markerLeft;moveWidth=markerWidth;
        animate(4,s.duration(panel?REVEAL:FOCUS),v->{moveFraction=v;redraw(5);});
        if(panel){
            s.animatingDock=false;s.focus=1;
            animate(1,s.duration(REVEAL),v->{s.reveal=v;redraw(4);});
        }else{
            s.reveal=1;
            boolean expand=!s.library&&s.row==1&&s.dock.size()==6&&s.quality!=2&&(s.animatingDock||lastDock!=s.selected);
            float[] start=s.expansion.clone();
            if(expand&&!s.animatingDock)for(int i=0;i<6;i++)start[i]=s.dock.get(lastDock).key.equals(RHS)?1f/6:i==lastDock?1:0;
            lastDock=s.selected;
            animate(1,s.duration(FOCUS),v->{
                s.focus=v;s.animatingDock=expand&&v<1&&s.dock.size()==6;
                if(s.animatingDock)for(int i=0;i<6;i++){
                    float goal=s.dock.get(s.selected).key.equals(RHS)?1f/6:i==s.selected?1:0;
                    s.expansion[i]=start[i]+(goal-start[i])*v;
                }
                if(visible){
                    if(s.library||s.row==1)layers[3].invalidate();
                    else if(s.row==0)redraw(1,2);
                    else layers[LOWER].invalidate();
                }
            });
        }
        if(acrossDock)redraw(3,5);
        else redraw(1,2,3,4,5);
    }
    void progress(boolean active){
        if(!active||s.motion==0||s.quality==2||s.ambient){if(anim[2]!=null)anim[2].cancel();step=0;return;}
        if(!visible||anim[2]!=null&&anim[2].isRunning())return;
        animate(2,1300,v->{step=v;redraw(5);});
        if(anim[2]!=null&&anim[2].isRunning()){anim[2].setRepeatCount(18);anim[2].setRepeatMode(ValueAnimator.REVERSE);}
    }
    // The renderer samples one texture for each lens. Neither x nor the moving width
    // is part of its cache key. Only the worker composites bevels and six-stop gradients.
    private static final class Lens {
        final String skin;
        final int[] colors;
        Bitmap bitmap;
        Lens(String name,int[] palette){skin=name;colors=palette.clone();}
    }
    private final Lens[] lenses=new Lens[32];
    // Four variants per favourite (wide/compact, active/inactive) have permanent
    // slots while HOME is visible. Cards and library pages cannot displace them.
    private final Lens[] dockLenses=new Lens[6*4];
    private final ArrayList<Item> warmed=new ArrayList<>(6);
    private final Bitmap[] logos=new Bitmap[6];
    private final String[] logoKeys=new String[6];
    private final Paint logoPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    @Override void dockIcon(int index,String key,float cx,float cy,float size){
        if(index>=logos.length){super.dockIcon(index,key,cx,cy,size);return;}
        if(!key.equals(logoKeys[index])){
            logoKeys[index]=key;logos[index]=null;
        }
        Bitmap b=logos[index];
        if(b==null)b=logos[index]=marks.get(key);
        if(b==null){
            logoMisses++;
            super.dockIcon(index,key,cx,cy,size);return;
        }
        logoDraws++;
        float half=size*.5f;
        area.set(cx-half,cy-half,cx+half,cy+half);
        canvas.drawBitmap(b,null,area,logoPaint);
    }
    private int nextLens,epoch;
    private boolean lensRefresh;
    private void publish(Lens entry,Bitmap result,int generation){
        if(!alive||generation!=epoch)return;
        entry.bitmap=result;
        if(result!=null&&visible&&!lensRefresh){
            lensRefresh=true;
            root.postOnAnimation(()->{lensRefresh=false;redraw(2,3,4);});
        }
    }
    // Decode each glass stencil at most once while preparing the dock.
    private final LruCache<String,Bitmap> skins=new LruCache<>(4);
    private void compose(Lens entry,int generation){
        try{
            Bitmap skin=skins.get(entry.skin);
            if(skin==null){
                try(InputStream stream=app.getAssets().open("atmos/marks/"+entry.skin+".png")){
                    skin=BitmapFactory.decodeStream(stream);
                }
                if(skin==null)return;
                skins.put(entry.skin,skin);
            }
            float scale=.667f;
            int w=Math.round(skin.getWidth()*scale),h=Math.round(skin.getHeight()*scale);
            float r=scale*(entry.skin.equals("glass_card")?21:25);
            Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            Canvas output=new Canvas(result);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            p.setShader(new LinearGradient(0,0,0,h,entry.colors,DEPTH,Shader.TileMode.CLAMP));
            output.drawRoundRect(0,0,w,h,r,r,p);
            p.setShader(null);
            output.drawBitmap(skin,null,new Rect(0,0,w,h),p);

            root.post(()->publish(entry,result,generation));
        }catch(IOException|OutOfMemoryError ignored){ /* retain the inexpensive gradient fallback */ }
    }
    private Lens createLens(String skin,int[] colors){
        Lens entry=new Lens(skin,colors);
        int generation=epoch;
        if(alive)decode.execute(()->compose(entry,generation));
        return entry;
    }
    private Lens sharedLens(String skin,int[] colors){
        for(Lens l:lenses){
            if(l==null)break;
            if(l.skin.equals(skin)&&Arrays.equals(l.colors,colors))return l;
        }
        Lens l=createLens(skin,colors);
        lenses[nextLens]=l;nextLens=(nextLens+1)%lenses.length;
        return l;
    }
    private Lens favourite(int i,boolean wide,boolean on){
        int slot=4*i+(wide?2:0)+(on?1:0);
        Lens entry=dockLenses[slot];
        if(entry==null||!Arrays.equals(entry.colors,tones)){
            entry=createLens(wide?"glass_focus":"glass_tile",tones);
            dockLenses[slot]=entry;
        }
        return entry;
    }
    @Override void warmDock(){
        if(warmed.equals(s.dock)||s.dock.size()>logos.length)return;
        warmed.clear();warmed.addAll(s.dock);
        for(int i=0;i<warmed.size();i++){
            Item app=warmed.get(i);
            for(int state=0;state<2;state++){
                crystalColors(app,state==1);
                favourite(i,false,state==1);favourite(i,true,state==1);
            }
            for(int col=1;col<=3;col++){
                plateColors(rowTint(col,app,true),false);
                sharedLens("glass_card",tones);
            }
        }
    }
    private void drawLens(Lens l,float x,float y,float w,float h,float r){
        if(l.bitmap==null){
            glassMisses++;
            rect(x,y,w,h,r,l.colors[1],l.colors[3],0);return;
        }
        area.set(x,y,x+w,y+h);brush.setColor(Color.WHITE);
        canvas.drawBitmap(l.bitmap,null,area,brush);
    }
    @Override void dockGlass(int i,float x,float y,float w,float h,boolean on){
        if(i>=logos.length){super.dockGlass(i,x,y,w,h,on);return;}
        drawLens(favourite(i,w>335,on),x,y,w,h,RADIUS);
    }
    @Override void lens(float x,float y,float w,float h,float r,int[] colors,String skin){
        drawLens(sharedLens(skin,colors),x,y,w,h,r);
    }
    @Override void rect(float x,float y,float w,float h,float r,int fill,int end,float stroke){
        area.set(x,y,x+w,y+h);
        brush.setColor(fill);
        brush.setStyle(stroke==0?Paint.Style.FILL:Paint.Style.STROKE);
        brush.setStrokeWidth(stroke);
        if(end!=fill){
            brush.setColor(Color.WHITE);
            brush.setShader(new LinearGradient(x,y,x+(w>=1900?0:w*.22f),y+h,fill,end,Shader.TileMode.CLAMP));
        }
        canvas.drawRoundRect(area,r,r,brush);brush.setShader(null);
    }
    // A single unit gradient is shared across positions, colours and sizes.
    private final RadialGradient halo=new RadialGradient(0,0,1,
        new int[]{0xffffffff,0xc4ffffff,0x3affffff,0x00ffffff},
        new float[]{0,.32f,.73f,1},Shader.TileMode.CLAMP);
    @Override void wash(float x,float y,float rx,float ry,int color){
        canvas.save();canvas.translate(x,y);canvas.scale(rx,ry);
        brush.setStyle(Paint.Style.FILL);brush.setColor(Color.WHITE);
        brush.setShader(halo);brush.setColorFilter(filters.get(color));
        canvas.drawRect(-1,-1,1,1,brush);
        brush.setColorFilter(null);brush.setShader(null);canvas.restore();
    }
    @Override void glow(float x,float y,float radius,int color){
        brush.setStyle(Paint.Style.FILL);brush.setColor(Color.WHITE);
        brush.setShader(new RadialGradient(x,y,radius,color,color&0xffffff,Shader.TileMode.CLAMP));
        canvas.drawRect(x-radius,y-radius,x+radius,y+radius,brush);brush.setShader(null);
    }
    @Override void text(String t,float x,float base,float w,float size,int color,int align){
        if(t==null||w<=0)return;
        brush.setColor(color);brush.setStyle(Paint.Style.FILL);brush.setTextSize(size);
        brush.setTypeface(size>60?light:Typeface.DEFAULT);
        brush.setTextAlign(align==0?Paint.Align.LEFT:align==1?Paint.Align.RIGHT:Paint.Align.CENTER);
        if(brush.measureText(t)>w)t=t.substring(0,brush.breakText(t,true,Math.max(0,w-brush.measureText("…")),null))+"…";
        canvas.drawText(t,x,base,brush);
    }
    @Override void image(String key,float x,float y,float w,float h,int color,float radius){
        boolean wall=key.startsWith("wall")&&(key.length()==5||key.startsWith("wall:"));
        if(wall&&key.startsWith("wall:")&&missing.contains(key)){image("wall3",x,y,w,h,color,radius);return;}
        if(wall){wanted=key;idleArt=null;}
        boolean idle=isIdle(key);
        if(idle&&missing.contains(key)&&!"idle0".equals(key)){image("idle0",x,y,w,h,color,radius);return;}
        Bitmap bm=idle?(key.equals(idleKey)?idleArt:null):wall?wallpaper:marks.get(key);
        if((bm==null||wall&&!key.equals(current))&&!missing.contains(key)&&alive&&pending.add(key)){
            decode.execute(()->load(key,wall));
        }
        if(bm==null)return;
        brush.setColor(Color.WHITE);
        if(color!=0)brush.setColorFilter(filters.get(color));
        area.set(x,y,x+w,y+h);
        if(radius>0){
            canvas.save();crop.reset();crop.addRoundRect(area,radius,radius,Path.Direction.CW);canvas.clipPath(crop);
            float factor=Math.max(w/bm.getWidth(),h/bm.getHeight());
            area.inset((w-bm.getWidth()*factor)/2,(h-bm.getHeight()*factor)/2);
        }
        canvas.drawBitmap(bm,null,area,brush);
        if(radius>0)canvas.restore();
        brush.setColorFilter(null);
    }
    void poster(String id,Bitmap bitmap){if(bitmap!=null){marks.put(id,bitmap);missing.remove(id);}}
    private static boolean isIdle(String key){
        return key.startsWith("idle")&&(key.length()==5||key.startsWith("idle:"));
    }
    private void load(String key,boolean wall){
        Bitmap bitmap=null;
        try{
            if(key.startsWith("pic:")||key.startsWith("wall:")||key.startsWith("idle:")){
                bitmap=PictureStore.read(app,key.substring(key.indexOf(':')+1),key.startsWith("pic:"));
            }else if(!key.startsWith("poster:"))try(InputStream stream=app.getAssets().open("atmos/"+(wall?key+".webp":"marks/"+key+(key.startsWith("scene")&&!key.contains(".")?".webp":".png")))){
                bitmap=BitmapFactory.decodeStream(stream);
            }catch(IOException e){
                if(!wall&&key.contains(".")){
                    Drawable icon=app.getPackageManager().getApplicationIcon(key).mutate();
                    bitmap=Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888);
                    float f=168f/Math.max(1,Math.max(icon.getIntrinsicWidth(),icon.getIntrinsicHeight()));
                    int dx=Math.max(1,(int)(icon.getIntrinsicWidth()*f/2)),dy=Math.max(1,(int)(icon.getIntrinsicHeight()*f/2));
                    icon.setBounds(96-dx,96-dy,96+dx,96+dy);icon.draw(new Canvas(bitmap));
                }
            }
        }catch(Exception|OutOfMemoryError ignored){bitmap=null;}
        Bitmap ready=bitmap;
        Bitmap mask=null;
        if(wall&&bitmap!=null)try{mask=material(bitmap,("wall"+ASTRA).equals(key));}catch(OutOfMemoryError ignored){}
        Bitmap cached=mask;
        root.post(()->{
            pending.remove(key);
            if(!alive||!visible)return;
            if(ready==null){missing.add(key);if(wall||isIdle(key))redraw(0);return;}
            if(isIdle(key)){
                String expected=s.idlePhoto().isEmpty()?"idle"+s.scene():"idle:"+s.idlePhoto();
                if(s.ambient&&(key.equals(expected)||("idle0".equals(key)&&missing.contains(expected)))){
                    idleArt=ready;idleKey=key;redraw(0);
                }
            }else if(wall){
                if(!wanted.equals(key))return;
                boolean swap=wallpaper!=null;
                wallpaper=ready;current=key;
                surface=cached==null?null:new BitmapShader(cached,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                if(swap&&s.quality!=2&&s.motion!=0){
                    layers[0].setAlpha(.5f);layers[0].animate().alpha(1).setDuration(s.duration(FADE)).start();
                }
                redraw(0);
            }else {
                for(int i=0;i<logoKeys.length;i++)if(key.equals(logoKeys[i]))logos[i]=ready;
                marks.put(key,ready);
                if(key.startsWith("pic:")||key.startsWith("mini"))redraw(4);
                else redraw(1,2,3,4);
            }
        });
    }
}
