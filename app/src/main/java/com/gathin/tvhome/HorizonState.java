package com.gathin.tvhome;

import java.util.*;

/** Values are published on the UI thread. Monotonic deadlines survive wall-clock changes. */
final class HorizonState {
    static final int WHITE=0xfff3f7ff, SOFT=0xffbac9e1, MINT=0xff8fb6ff, WARN=0xffffc182,
        GLASS=0xc51a3033, EDGE=0x23ffffff, BLACK=0xff071416, DARK=0xed102426;
    static final int FOCUS=145, PRESS=75, REVEAL=210, FADE=380, INSET=84, RADIUS=25, STROKE=4;
    static final String[] SAVERS={"Горизонт","Горизонт OLED","Орбита","Затмение"};
    final List<String> photos=new ArrayList<>();
    String photo="",userWall="",userIdle="",samplePhoto="";
    boolean importing,showAstra;
    void gallery(String ids,String wall,String idle){
        photos.clear();photos.addAll(GalleryRules.parse(ids));
        userWall=photos.contains(wall)?wall:"";
        userIdle=photos.contains(idle)?idle:"";
    }
    boolean customHome(){return !showAstra&&!userWall.isEmpty();}
    String wallName(){return customHome()?"Моё фото "+(photos.indexOf(userWall)+1):THEMES[theme];}
    String idleName(){return userIdle.isEmpty()?SAVERS[saver]:"Моё фото "+(photos.indexOf(userIdle)+1);}
    String idlePhoto(){return !samplePhoto.isEmpty()?samplePhoto:preview<0&&demo<0?userIdle:"";}
    int saver,preview=-1,demo=-1;
    long idleSince;
    int scene(){return preview>=0?preview:demo>=0?demo:saver;}
    boolean previewKey(int k){
        if(preview<0)return false;
        if(k==21||k==22){preview=(preview+(k==21?SAVERS.length-1:1))%SAVERS.length;return false;}
        boolean save=k==23||k==66||k==160;
        if(save)saver=menuIndex=preview;
        preview=-1;ambient=false;
        return save;
    }
    static final String[] THEMES={"Atmosphere","Monolith","Dawn","Night","Light","Astra"};
    static final int ASTRA=5;
    static int homeTheme(int legacy,boolean astra){
        return astra?ASTRA:clamp(legacy,ASTRA);
    }
    static final String[] PERIODS={"Авто","Утро","День","Вечер","Ночь","Без адаптации"};
    static final String[] QUALITY={"Full","Balanced","Lite"};
    static final String RHS="studio.readheadsound.rhs", YT="org.smarttube.stable";
    static final class Item {
        final String key,name,detail,icon;
        final int color,accent;
        float progress=-1;
        Item(String k,String n,String d,String i){this(k,n,d,i,0xff193638,MINT);}
        Item(String k,String n,String d,String i,int c,int a){
            key=k;name=n;detail=d;icon=i;color=c;accent=a;
        }
        static Item app(String pkg,String label) {
            int bg=0xff23454a, light=0xffe2ecff;
            String desc="Приложение";
            switch(pkg) {
                case YT: case "ru.sberdevices.startube":
                    label="YouTube";desc="Видео и музыка";bg=0xffba1327;light=0xffff7779;break;
                case "ru.kinopoisk.tv":label="Кинопоиск";desc="Фильмы и сериалы";bg=0xff181b24;light=0xffff904f;break;
                case "ru.more.play":label="Okko";desc="Онлайн-кинотеатр";bg=0xff5524af;light=0xffbb9aff;break;
                case "org.videolan.vlc":label="VLC";desc="Медиаплеер";bg=0xffb65d15;light=0xffffb766;break;
                case "com.zvuk.tvsalute":label="Звук";desc="Музыка и подкасты";bg=0xff006f54;light=0xff63e1b0;break;
                case "org.xbmc.kodi":bg=0xff135978;light=0xff67d3fc;break;
                case "org.amnezia.vpn":bg=0xff232736;light=0xffffe48d;break;
                case "com.tiktok.tv":light=0xff65efe3;break;
                case RHS:label="RHS";bg=0xff113731;light=0xff65e2cb;break;
                default:break;
            }
            return new Item(pkg,label,desc,pkg,bg,light);
        }
    }
    static final class Pulse {
        final String text,action;
        final long until;
        final int color;
        final float level;
        Pulse(String t,String a,long u,int c,float l){text=t;action=a;until=u;color=c;level=l;}
    }
    static final class Line {
        Pulse critical,user,operation,info,warning,dismissed;
        long lastInfo=-5000;
        void act(String text,long now,int color,float level) {
            user=new Pulse(text,"",now+1700,color,level);
        }
        void notify(String text,long now,int color) {
            if(now-lastInfo<1200 || (info!=null && text.equals(info.text)&&now-lastInfo<9000))return;
            lastInfo=now;info=new Pulse(text,"",now+3000,color,-1);
        }
        Pulse top(long now,boolean cinema){
            if(critical!=null)return critical;
            if(user!=null&&now<user.until)return user;
            if(operation!=null&&now<operation.until)return operation;
            if(warning!=null)return warning;
            return !cinema&&info!=null&&now<info.until?info:null;
        }
    }
    final Line line=new Line();
    final List<Item> apps=new ArrayList<>(), dock=new ArrayList<>(), media=new ArrayList<>(), inputs=new ArrayList<>();
    final List<Item> quick=new ArrayList<>(), extras=new ArrayList<>(), menu=new ArrayList<>();
    String panel="",heading="",sub="", time="–:–",date="",city="",temp="—",weather="cloud",forecast="",weatherNote="Нет данных",
        route="Аудиовыход ТВ",net="Проверка сети",networkIcon="info",blue="Нет данных",storage="—",source="Выбор входа",
        vpnError="",contextKey="", contextTitle="",sleep="Выключен",status="",lastInput="";
    int theme,quality=1,period,phase=2,clock,volume=-1,max=0,signal=-1,temperature,minutes,shift;
    boolean glass=true;
    boolean glassEnabled(){return glass&&quality!=2;}
    int volumeBars(){
        if(muted||max<=0||volume<=0)return 0;
        return Math.max(1,Math.min(8,Math.round(8f*volume/max)));
    }
    boolean muted,vpn,vpnKnown,waiting,disconnect,online,netKnown,bluetooth,a2dp,night,usb,game,power,cinema,ambient,library,
        weatherValid,stale,pressed,low,weatherEnabled=false,scanning,btConnecting;
    int row=1,col,selected,menuIndex,appIndex,motion=1;
    float reveal=1f,focus=1f,launch=-1;
    final float[] expansion=new float[6];
    boolean animatingDock;
    final HorizonLight light=new HorizonLight();
    long now;
    int duration(int ms){return motion==0?0:quality==2||motion==2?Math.min(85,ms):ms;}
    String outputMark(){
        if(a2dp)return "bt";
        if(route.equals("Наушники"))return "headset";
        return route.toUpperCase(Locale.ROOT).contains("HDMI")?"input":sound();
    }
    String volumeText(){return muted?"Без звука":max>0&&volume>=0?Math.round(100f*volume/max)+"%":"—";}
    String sound(){return "sound"+(muted?4:volume<=0||max<=0?0:Math.min(3,(volume*3+max-1)/max));}
    String vpnLabel(){return waiting?(disconnect?"Отключение…":"Подключение…"):!vpnKnown?"Проверка…":vpn?"Подключён":"Отключён";}
    String vpnMark(){return waiting||!vpnKnown?"clock":vpn?"vpn":"off";}
    static int signal(int previous,int db) {
        if(db<=-127||db>=0)return -1;
        int[] steps={-82,-70,-57};
        int v=1;
        for(int t:steps)if(db>=t)v++;
        if(previous>0&&previous<=4&&Math.abs(previous-v)==1&&Math.abs(db-steps[Math.min(previous,v)-1])<3)return previous;
        return v;
    }
    static int period(int minute,int sunrise,int sunset) {
        if(sunset<=sunrise){sunrise=420;sunset=1140;}
        if(minute<sunrise-45||minute>=sunset+180)return 4;
        if(minute<sunrise+120)return 1;
        return minute<sunset-60?2:3;
    }
    static String weather(int w,boolean day,double wind) {
        if(w<0)return "info";
        if(w>=95)return "storm";
        if(w==66||w==67||w==56||w==57||w==85||w==86)return w>=85?"snow":"mix";
        if(w>=70&&w<80)return "snow";
        if(w==65||w==82)return "heavy";
        if(w>=60)return "rain";
        if(w>=50)return "drizzle";
        if(w>=45)return "fog";
        if(wind>=40)return "wind";
        if(w==3)return "cloud";
        return w==0?(day?"sun":"moon"):(day?"part":"nightcloud");
    }
    Item target(){return dock.isEmpty()?null:dock.get(Math.min(selected,dock.size()-1));}
    int accent(){
        if(library&&panel.isEmpty()&&!apps.isEmpty())return apps.get(appIndex).accent;
        if(!panel.isEmpty()||row!=1||target()==null)return MINT;
        return target().accent;
    }
    void refresh(){
        quick.clear();
        quick.add(new Item("toggle","VPN",vpnLabel(),vpnMark()));
        quick.add(new Item("audio","Звук",route,sound()));
        quick.add(new Item("input","Источник",source,"input"));
        quick.add(new Item("sleep","Таймер сна",sleep,"moon"));
        extras.clear();
        extras.addAll(media);
        if(extras.isEmpty()) {
            extras.add(new Item("control","Управление","Настройки ТВ","gear"));
            extras.add(new Item("cinema","Кино",cinema?"Включён":"Тихий режим","film"));
            extras.add(new Item("ambient","Интерьер",idleName(),"ambient"));
            extras.add(new Item("look","Оформление",wallName(),"sliders"));
        }
        col=Math.min(col,count(row)-1);
        selected=Math.min(selected,Math.max(0,dock.size()-1));
        appIndex=Math.min(appIndex,Math.max(0,apps.size()-1));
        if(row==1)selected=col;
    }
    int count(int r){return Math.max(1,r==0?5:r==1?dock.size():r==2?quick.size():extras.size());}
    static int clamp(int v,int size){return Math.max(0,Math.min(size-1,v));}
    void move(int dx,int dy){
        if(!panel.isEmpty()){menuIndex=clamp(menuIndex+dy,menu.size());return;}
        if(library){
            if(dy>0&&appIndex/5==(apps.size()-1)/5)return;
            if(dy<0&&appIndex<5)return;
            if(dx!=0&&(appIndex+dx<0||(appIndex+dx)/5!=appIndex/5))return;
            appIndex=clamp(appIndex+dx+5*dy,apps.size());return;
        }
        int next=clamp(row+dy,4);
        if(next!=row){
            float x=row==0?(col==0?.2f:.59f+.115f*(col-1)):(col+.5f)/count(row);
            col=next==0?(x<.4f?0:clamp(Math.round((x-.59f)/.115f)+1,5)):clamp((int)(x*count(next)),count(next));
            row=next;
        }else col=clamp(col+dx,count(row));
        if(row==1)selected=col;
    }
    String action(){
        if(!panel.isEmpty())return menu.isEmpty()?"back":menu.get(clamp(menuIndex,menu.size())).key;
        if(library)return apps.isEmpty()?"back":apps.get(appIndex).key;
        if(row==0)return new String[]{"weather","toggle","audio","network","control"}[col];
        if(row==1)return dock.isEmpty()?"library":dock.get(col).key;
        return (row==2?quick:extras).get(col).key;
    }
}
