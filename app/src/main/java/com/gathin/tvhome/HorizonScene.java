package com.gathin.tvhome;

import static com.gathin.tvhome.HorizonState.*;
import java.util.List;

/** Logical 1920 × 1080 composition, also exercised by the desktop proof renderer. */
abstract class HorizonScene {
    final HorizonState s;
    HorizonScene(HorizonState state){s=state;}
    abstract void rect(float x,float y,float w,float h,float r,int fill,int end,float stroke);
    static final float[] DEPTH={0,.075f,.43f,.79f,.955f,1};
    final int[] tones=new int[DEPTH.length];
    abstract void lens(float x,float y,float w,float h,float r,int[] colors,String skin);
    void crystalColors(Item a,boolean on){
        int base=mix(a.color,HorizonLight.pigment(a),on?.3775f:.07f),light=a.accent;
        tones[0]=alpha(mix(base,WHITE,.30f),212);
        tones[1]=alpha(mix(base,light,.28f),on?205:183);
        tones[2]=alpha(mix(base,0xff060817,.38f),166);
        tones[3]=alpha(mix(base,0xff030815,.59f),209);
        tones[4]=alpha(mix(base,light,.31f),192);
        tones[5]=alpha(mix(light,WHITE,.19f),213);
    }
    static float iconOffset(float width){
        // Keep the compact logo centred and approach the expanded inset continuously.
        float ease=Math.max(0,Math.min(1,(width-274)/116f));
        ease=ease*ease*(3-2*ease);
        float compact=Math.min(width*.5f,137);
        return compact+(108-compact)*ease;
    }
    static float labelOpacity(float width){
        return Math.max(0,Math.min(1,(width-374)/64f));
    }
    void dockIcon(int index,String name,float x,float y,float size){
        glyph(name,x,y,size,0);
    }
    void dockGlass(int index,float x,float y,float w,float h,boolean on){
        lens(x,y,w,h,RADIUS,tones,w>335?"glass_focus":"glass_tile");
    }
    void warmDock(){}
    abstract void text(String value,float x,float baseline,float max,float size,int ink,int align);
    abstract void image(String name,float x,float y,float w,float h,int tint,float radius);
    abstract void glow(float x,float y,float radius,int color);
    abstract void wash(float x,float y,float rx,float ry,int color);
    static int alpha(int color,int value){return color&0xffffff|value<<24;}
    static int mix(int a,int b,float t){
        return 0xff000000|Math.round((a>>16&255)*(1-t)+(b>>16&255)*t)<<16|
            Math.round((a>>8&255)*(1-t)+(b>>8&255)*t)<<8|Math.round((a&255)*(1-t)+(b&255)*t);
    }
    void box(float x,float y,float w,float h,float r,int fill){rect(x,y,w,h,r,fill,fill,0);}
    void label(String t,float x,float y,float w,float size,int ink){text(t,x,y,w,size,ink,0);}
    void glyph(String key,float x,float y,float size,int ink){image(key,x-size/2,y-size/2,size,size,ink,0);}
    void focus(float x,float y,float w,float h,float r,boolean on){
        if(!on&&s.glassEnabled()&&s.panel.isEmpty())return;
        int color=on?(s.pressed?MINT:WHITE):EDGE;
        float d=on?2+s.focus*3:0;
        rect(x-d,y-d,w+2*d,h+2*d,r+d,color,color,on?STROKE:1.5f);
    }
    boolean active(int row,int col){return s.panel.isEmpty()&&!s.library&&s.row==row&&s.col==col;}
    void underlay(){box(0,0,1920,1080,0,BLACK);}
    abstract void reflection(float x,float y,float height,int color);
    void wall(){
        if(s.ambient){
            box(0,0,1920,1080,0,0xff000000);
            String photo=s.idlePhoto();
            image(photo.isEmpty()?"idle"+s.scene():"idle:"+photo,-10+s.shift,-8+s.shift/2,1940,1096,0,0);
            if(!photo.isEmpty())box(0,0,1920,1080,0,0x70000917);
            return;
        }
        underlay();
        // Keep the horizon in the gap between the longest date and the expanded dock.
        // The material and wallpaper must always have the same transform.
        boolean custom=s.customHome(),astra=!custom&&s.theme==ASTRA;
        float y=astra?118:!custom&&s.theme==0?-110:0,height=astra?784:1080;
        image(custom?"wall:"+s.userWall:"wall"+s.theme,0,y,1920,height,0,0);
        if(custom)box(0,0,1920,900,0,0x48000814);
        HorizonLight light=s.light;
        if(s.quality!=2){
            if(s.phase>0){
                int c=s.phase==1?0x55ffd8a6:s.phase==2?0x223bbfd2:s.phase==3?0x49ff926c:0x462e3188;
                int opacity=(c>>>24)/(astra?3:1);
                if(opacity>0)wash(1250,250,960,960,alpha(c,opacity));
            }

            Pulse p=s.line.top(s.now,s.cinema);
            if(p!=null&&p.color==WARN)glow(1610,190,385,alpha(WARN,65));
        }
        if(light.amount>.001f){
            float strength=light.amount*(s.phase==4?.86f:1f)*(s.launch>=0?1-s.launch:1);
            wash(light.center,astra?408:422,astra?465:520,astra?215:298,alpha(light.hue,Math.round((astra?120:106)*strength)));
            reflection(light.center,y,height,alpha(light.hue,Math.round(255*strength)));
        }
        scrim();
        if(s.cinema)box(0,0,1920,1080,0,0x6600070c);
    }
    void scrim(){
        if(!s.customHome()&&s.theme==ASTRA){
            box(0,0,1920,118,0,0xff050a17);
            rect(0,118,1920,177,0,0xff050a17,0x00050a17,0);
            if(s.phase==4&&s.quality!=2)box(0,295,1920,605,0,0x22050a17);
            rect(0,360,1920,540,0,0x00070d19,0xff070d19,0);
            box(0,900,1920,180,0,0xff070d19);
            return;
        }
        if(s.phase==4&&s.quality!=2)box(0,0,1920,1080,0,0x4404051a);
        rect(0,0,1920,420,0,0x90010911,0x00010911,0);
        if(!s.ambient){
            rect(0,325,1920,575,0,0x00041015,0xff071316,0);
            box(0,900,1920,180,0,0xff071316);
        }
    }
    // Geometry is shared by the focus outline and the moving line, including weather.
    static final int[] TOP_X={473,1260,1435,1607,1730};
    static final int[] TOP_W={332,158,155,105,106};
    static float topCenter(int i){return TOP_X[i]+TOP_W[i]*.5f;}
    static float topSpan(int i){return TOP_W[i]-(i==0?120:20);}
    void plateColors(int tint,boolean on){
        int top=mix(0xff182432,tint,on?.36f:.16f);
        tones[0]=alpha(mix(top,WHITE,.20f),169);
        tones[1]=alpha(top,201);
        tones[2]=alpha(mix(top,0xff09141d,.54f),189);
        tones[3]=alpha(mix(0xff06101c,tint,.14f),219);
        tones[4]=alpha(mix(0xff07131d,tint,on?.44f:.28f),198);
        tones[5]=alpha(mix(tint,WHITE,.16f),152);
    }
    void plate(float x,float y,float w,float h,float r,int tint,boolean on){
        plateColors(tint,on);
        lens(x,y,w,h,r,tones,"glass_card");
    }
    int rowTint(int i){
        return rowTint(i,s.target(),s.row==1);
    }
    static int rowTint(int i,Item app,boolean focused){
        int base=i==1?0xff7279bc:i==3?0xff8059b0:0xff528fa9;
        return app==null||!focused?base:mix(base,app.accent,.32f);
    }
    void meter(float x,float y){
        if(s.volume<0||s.max<=0)return;
        int bars=s.volumeBars();
        for(int i=0;i<8;i++)box(x+10*i,y-12,6,24,3,i<bars?0xffcde7ff:0x38b8d7f5);
    }
    void top(){
        if(s.ambient)return;
        image("astralume_word",INSET,40,322,69,0,0);
        if(s.library){text("←  Назад",1835,85,250,26,SOFT,1);return;}
        int right=1218;
        for(String i:new String[]{s.minutes>0?"moon":"",s.usb?"usb":"",s.game?"game":"",s.power?"power":"",s.bluetooth&&!s.a2dp?"bt":"",s.cinema?"film":""}){
            if(!i.isEmpty()&&(s.line.top(s.now,s.cinema)==null||s.panel.isEmpty())){glyph(i,right,73,30,MINT);right-=51;}
        }
        int vpn=s.waiting?0xffabc9ed:!s.vpnKnown?0xff647184:s.vpn?0xff64d9aa:SOFT;
        badge(1,s.vpnMark(),"VPN",vpn);
        badge(2,s.sound(),s.volumeText(),s.muted?WARN:WHITE);
        badge(3,s.networkIcon,"",s.netKnown&&!s.online?WARN:WHITE);
        badge(4,"gear","",WHITE);
    }
    void badge(int i,String icon,String t,int color){
        int x=TOP_X[i],w=TOP_W[i];
        if(active(0,i)){if(s.glassEnabled())rect(x,38,w,68,21,0x84455d71,0xab13232c,0);
            else box(x,38,w,68,21,GLASS);
            focus(x,38,w,68,21,true);}
        glyph(icon,t.isEmpty()?topCenter(i):x+32,72,icon.startsWith("wifi")?40:37,color);
        if(!t.isEmpty())label(t,x+61,82,w-65,27,color);
        if(i==1)box(x+132,68,9,9,5,color);
    }
    float markerLeft=-1,markerWidth,moveFrom,moveWidth,moveFraction=1;
    static final float GAP=22;
    float dockWidth(int i){
        int n=s.dock.size();
        if(n==0)return 1752;
        float base=(1752-GAP*(n-1))/n;
        if(n<5)return base;
        float share=s.animatingDock&&n==6?s.expansion[i]:
              RHS.equals(s.target().key)?1f/n:i==s.selected?1:0;
        return base+230*(share-1f/n);
    }
    float dockX(int index){
        float x=INSET;
        for(int i=0;i<index;i++)x+=dockWidth(i)+GAP;
        return x;
    }
    void line(float step){
        if(s.ambient)return;
        Pulse p=s.line.top(s.now,s.cinema);
        if(p==s.line.dismissed&&p!=s.line.critical)p=null;
        int color=p==null?s.light.line:p.color;
        boolean tile=p==null&&s.launch<0&&s.row==1&&s.panel.isEmpty()&&!s.library;
        float width=1752,start=INSET;
        box(start,121,width,2,1,0x68eaffff);
        float len=230;
        if(p!=null&&p.level>=0)len=p.level*width;
        else if(p!=null&&p==s.line.operation)start+=step*(width-len);
        else if(p==null&&s.launch>=0)len=width*s.launch;
        else if(p!=null)len=width;
        else if(s.library&&s.panel.isEmpty()){len=331;start+=s.appIndex%5*355;}
        else if(!s.panel.isEmpty()){len=560;start+=width-len;}
        else if(s.row==0){len=topSpan(s.col);start=topCenter(s.col)-len*.5f;}
        else if(s.row==1)len=dockX(s.col)+dockWidth(s.col)-INSET;
        else {len=(width+GAP)/s.count(s.row)-GAP;start+=(len+GAP)*s.col;}
        if(p==null&&s.launch<0){
            // The dock already animates its widths. Anchor the left end even on entry from the status row.
            if(moveFraction<1&&moveFrom>=0&&!tile){
                start=moveFrom+(start-moveFrom)*moveFraction;
                len=moveWidth+(len-moveWidth)*moveFraction;
            }
            markerLeft=start;markerWidth=len;
        }
        if(len>0){
            if(s.quality==0||s.light.amount>.1f)box(start,115,len,14,7,alpha(color,32));
            box(start,120,len,p==null?4:6,3,color);
            if(s.glassEnabled()&&p==null&&s.launch<0){
                float shine=Math.min(94,len*.64f);
                float cx=tile?start+len-shine*.75f:start+len*.5f;
                wash(cx,122,shine,7,alpha(color,111));
                shine=Math.min(shine,len*.32f);
                box(cx-shine*.5f,121,shine,2,1,0x9cffffff);
                if(tile){
                    wash(start+len-6,122,22,14,alpha(color,185));
                    box(start+len-12,116,12,12,6,WHITE);
                }
            }
        }
        if(p!=null&&(!s.panel.isEmpty()||s.library)){
            text(p.text,1150,84,716,26,p.color,1);
        }
    }
    void header(){
        if(s.library)return;
        if(s.ambient){
            int x=960+s.shift,y=456+s.shift/2;
            glyph("lume_star",x,y-216,54,0);
            text(s.time,x,y,1020,s.time.length()>5?124:166,WHITE,2);
            text(s.date,x,y+69,870,37,WHITE,2);
            if(s.weatherEnabled&&s.weatherValid&&!s.stale){
                glyph(s.weather,x-109,y+135,42,WHITE);
                label(s.temp+"   ·   "+s.city,x-74,y+146,356,32,SOFT);
            }
            if(s.preview>=0){
                text("‹     "+SAVERS[s.scene()]+"     ›",960,921,920,38,WHITE,2);
                text("ОК   Выбрать        Назад   Отмена",960,978,960,26,SOFT,2);
            }else if(s.now-s.idleSince>180000L){
                int fade=(int)Math.min(104,(s.now-s.idleSince-180000L)/4000L);
                box(0,0,1920,1080,0,alpha(0,fade));
            }
            return;
        }
        label(s.time,79,270,342,s.time.length()>5?73:110,WHITE);
        label(s.date,87,319,665,31,0xffd3e3e6);
        box(442,186,2,86,1,0x50ffffff);
        if(active(0,0)){box(TOP_X[0],165,TOP_W[0],120,24,GLASS);focus(TOP_X[0],165,TOP_W[0],120,24,true);}
        glyph(s.weatherValid?s.weather:"cloud",526,220,65,s.weatherValid?(s.temperature<0?0xffbbdcff:s.temperature>23?0xffffd7a5:WHITE):SOFT);
        label(s.weatherValid?s.temp:s.weatherEnabled?"Нет данных":"Погода",579,222,218,s.weatherValid?49:35,WHITE);
        label(s.weatherEnabled?s.city+(s.stale?" · кэш":""):s.city.isEmpty()?"Выбрать город":"Выключена",581,262,216,25,SOFT);
        Pulse event=s.line.top(s.now,s.cinema);
        if(!s.panel.isEmpty()||event==null&&s.cinema)return;
        String title=event==null?s.route:event.text;
        String detail=event==null?"Аудиовыход  ·  ТВ "+s.volumeText():"vpn".equals(event.action)?"Нажмите VPN для повтора":event.action;
        boolean two=!detail.isEmpty();
        boolean showMeter=s.glassEnabled()&&event==null&&s.volume>=0&&s.max>0;
        int x=showMeter?1208:1316,w=1836-x;
        if(s.glassEnabled())plate(x,175,w,115,24,0xff809fcf,false);
        else box(x,175,w,115,24,0xcf102426);
        focus(x,175,w,115,24,false);
        if(showMeter)meter(1733,232);
        glyph(event==null?s.outputMark():event.text.startsWith("Громкость")||s.muted?s.sound():"info",x+56,232,49,event==null?MINT:event.color);
        label(title,x+104,two?223:242,397,29,WHITE);
        if(two)label(detail,x+104,263,397,23,SOFT);
    }
    void content(){appsRow();lowerRows();}
    void appsRow(){
        if(s.ambient)return;
        if(s.library){catalog();return;}
        int n=s.dock.size();
        float x=INSET;
        for(int i=0;i<n;i++){
            Item a=s.dock.get(i);
            boolean chosen=i==s.selected&&!a.key.equals(RHS);
            float w=dockWidth(i);
            boolean on=active(1,i);
            float lift=on?(s.pressed?-3:10*s.focus):0;
            tile(a,x,393-lift,w,213+lift*2,on,chosen||s.animatingDock&&!a.key.equals(RHS),i);
            x+=w+GAP;
        }
        if(n==0){
            box(84,393,1752,213,25,GLASS);
            text("Все приложения",960,515,850,38,WHITE,2);
            focus(84,393,1752,213,25,active(1,0));
        }
    }
    void lowerRows(){
        if(s.ambient||s.library)return;
        cards(s.quick,2,659,108);
        label(s.media.isEmpty()?"Быстрый доступ":"Продолжить просмотр",84,837,850,34,WHITE);
        cards(s.extras,3,864,113);
        if(s.glassEnabled()&&!s.dock.isEmpty())warmDock();
        Item a=s.target();
        String hint=s.row==1&&a!=null&&!a.key.equals(RHS)?a.name+"    ·    Удерживайте ОК для действий":s.action().equals("toggle")?"Удерживайте ОК для выбора локации":"ОК    Выбрать";
        label(hint,85,1033,990,23,SOFT);
        text("Меню    Управление",1835,1033,665,23,SOFT,1);
    }
    void tile(Item a,float x,float y,float w,float h,boolean on,boolean expand,int index){
        int bg=on&&!a.key.equals("library")?mix(a.color,HorizonLight.pigment(a),.17f*s.focus):a.color;
        if(s.glassEnabled()){
            int pigment=HorizonLight.pigment(a);
            if(on)wash(x+w*.50f,y+h-3,w*.61f,38,alpha(pigment,Math.round(102*s.focus)));
            crystalColors(a,on);
            if(index<0)lens(x,y,w,h,RADIUS,tones,"glass_app");
            else dockGlass(index,x,y,w,h,on);
            if(on){
                float t=s.pressed?0:s.focus;
                wash(x+37+(w-82)*(.15f+.65f*(1-t)),y+4,68,11,alpha(WHITE,Math.round(136*t)));
                wash(x+w-60,y+h-5,72,13,alpha(a.accent,Math.round(166*t)));
            }
        }else rect(x,y,w,h,RADIUS,mix(bg,WHITE,.085f),mix(bg,BLACK,.26f),0);
        float size=Math.min(Math.min(h,w)*(a.key.equals("library")?.53f:.84f),184);
        float cx=x+(index<0?w/2:s.animatingDock?iconOffset(w):expand&&w>=395?108:w/2);
        if(index<0)glyph(a.icon,cx,y+h/2,size,0);
        else dockIcon(index,a.icon,cx,y+h/2,size);
        float opacity=s.animatingDock?labelOpacity(w):w>=395?1:0;
        if(expand&&opacity>0){
            float l=x+204;
            label(a.name,l,y+h/2-31,w-218,34,alpha(WHITE,Math.round(255*opacity)));
            label(a.detail,l,y+h/2+9,w-218,23,alpha(0xffe6eded,Math.round(255*opacity)));
            box(l,y+h/2+34,152,46,23,alpha(0,Math.round(56*opacity)));
            glyph("play",l+25,y+h/2+57,20,alpha(WHITE,Math.max(1,Math.round(255*opacity))));
            label("Открыть",l+46,y+h/2+65,103,22,alpha(WHITE,Math.round(255*opacity)));
        }
        focus(x,y,w,h,RADIUS,on);
    }
    void cards(List<Item> list,int row,int y,int h){
        int n=Math.min(4,list.size());
        float w=(1752-(n-1)*22f)/Math.max(n,1);
        for(int i=0;i<n;i++){
            Item a=list.get(i);
            float x=84+i*(w+22);
            boolean on=active(row,i),film=a.key.startsWith("watch:");
            int surface=on?0xf4365253:row==2?0xd61d3437:0xdc14282c;
            boolean glass=s.glassEnabled()&&!film;
            boolean vpn=glass&&a.key.equals("toggle");
            int led=s.waiting||!s.vpnKnown?WARN:s.vpn?0xff54ffad:SOFT;
            if(glass&&row==2){
                int tint=vpn&&s.vpnKnown&&s.vpn&&!s.waiting?0xff06b970:rowTint(i);
                plate(x,y,w,h,21,tint,on||vpn&&s.vpnKnown&&s.vpn&&!s.waiting);
                if(vpn){
                    if(s.vpnKnown&&s.vpn&&!s.waiting)wash(x+w-40,y+h/2,37,35,0x5600ff87);
                    box(x+w-46,y+h/2-6,12,12,6,led);
                }else if(a.key.equals("audio"))meter(x+w-101,y+36);
                else text("›",x+w-40,y+h/2+13,35,43,SOFT,2);
            }else if(!glass)box(x,y,w,h,21,surface);
            if(row==3&&!film){
                image("scene"+i,x,y,w,h,0,21);
                if(glass){
                    rect(x,y,w,h,21,on?0x98223b47:0xc3091623,0x39071324,0);
                    image("glass_card",x,y,w,h,0,0);
                }else rect(x,y,w,h,21,on?0x99213d40:0xe507171e,on?0x441d3544:0x9709161b,0);
            }
            if(film){
                image(a.icon,x,y,w,h,0,21);
                box(x,y,w,h,21,0x96020c10);
            }else glyph(a.icon,x+53,y+h*.5f,44,vpn?led:a.key.equals("toggle")?
                    (s.waiting||!s.vpnKnown?WARN:s.vpn?MINT:SOFT):MINT);
            float l=film?26:100;
            label(a.name,x+l,y+46,w-l-20,29,WHITE);
            label(a.detail,x+l,y+82,w-l-20,23,SOFT);
            if(a.progress>=0){box(x+26,y+h-16,w-52,4,2,EDGE);box(x+26,y+h-16,(w-52)*a.progress,4,2,MINT);}
            focus(x,y,w,h,21,on);
        }
    }
    void catalog(){
        box(0,134,1920,946,0,0xca071417);
        label("Все приложения",84,233,1250,58,WHITE);
        text(s.apps.size()+" на ТВ",1835,230,500,28,SOFT,1);
        int first=s.appIndex/15*15;
        for(int i=first;i<Math.min(first+15,s.apps.size());i++){
            Item a=s.apps.get(i);
            float x=84+i%5*355,y=282+(i-first)/5*239;
            tile(a,x,y,331,171,i==s.appIndex&&s.panel.isEmpty(),false,-1);
            if(!a.key.equals(RHS))text(a.name,x+165,y+207,327,26,i==s.appIndex?WHITE:SOFT,2);
        }
        label("Удерживайте ОК для действий",84,1030,910,24,SOFT);
        text((first/15+1)+"  /  "+Math.max(1,(s.apps.size()+14)/15),1835,1030,210,26,WHITE,1);
    }
    void drawer(){
        if(s.panel.isEmpty()||s.ambient)return;
        box(0,135,1920,945,0,alpha(BLACK,(int)(165*s.reveal)));
        float x=1162+(1-s.reveal)*185;
        if(s.glassEnabled())rect(x,151,700,887,38,0xf3223044,0xf509171e,0);
        else rect(x,151,700,887,38,0xff1b3436,0xff102125,0);
        focus(x,151,700,887,38,false);
        label(s.heading,x+45,230,602,46,WHITE);
        label(s.sub,x+46,282,612,25,SOFT);
        if("savers".equals(s.panel)){
            for(int i=0;i<s.menu.size();i++){
                Item a=s.menu.get(i);
                int y=320+i*155;
                boolean on=s.menuIndex==i;
                box(x+40,y,620,138,20,on?0xff344d73:0x0effffff);
                focus(x+40,y,620,138,20,on);
                image(a.icon,x+50,y+10,210,118,0,14);
                label(a.name,x+285,y+62,363,31,WHITE);
                label(a.detail,x+285,y+102,362,23,i==s.saver?MINT:SOFT);
            }
            label("←   Назад",x+47,992,410,25,SOFT);
            return;
        }
        int start=clamp(s.menuIndex-4,Math.max(1,s.menu.size()-5));
        for(int i=start;i<Math.min(start+6,s.menu.size());i++){
            Item a=s.menu.get(i);
            int y=316+(i-start)*106;
            boolean on=s.menuIndex==i;
            if(s.glassEnabled()&&on)plate(x+40,y,620,90,20,MINT,true);
            else box(x+40,y,620,90,20,on?0xff365657:0x0effffff);
            focus(x+40,y,620,90,20,on);
            if(a.icon.startsWith("pic:"))image(a.icon,x+47,y+22,76,45,0,9);
            else glyph(a.icon,x+85,y+45,38,on?WHITE:MINT);
            label(a.name,x+129,y+(a.detail.isEmpty()?55:39),475,28,WHITE);
            if(!a.detail.isEmpty())label(a.detail,x+129,y+71,475,22,SOFT);
            if(a.progress>=0)box(x+61,y+84,578*a.progress,4,2,MINT);
        }
        label("←   Назад",x+47,992,410,25,SOFT);
        text((s.menuIndex+1)+"  /  "+s.menu.size(),x+650,992,145,24,SOFT,1);
    }
}
