package com.gathin.tvhome;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static com.gathin.tvhome.HorizonState.*;

public class HorizonStateTest {
    private final HorizonState s=new HorizonState();
    private final HorizonMenus m=new HorizonMenus(s);
    private static Pulse event(String name,long until){return new Pulse(name,"",until,MINT,-1);}
    @Test public void galleryRejectsPathsAndDuplicatesAndCapsSlots(){
        String id="0123456789abcdef0123456789abcdef";
        assertFalse(GalleryRules.valid("../"+id));assertFalse(GalleryRules.valid(null));
        assertEquals(Collections.singletonList(id),GalleryRules.parse("invalid,"+id+","+id));
        StringJoiner batch=new StringJoiner(",");
        for(int i=0;i<20;i++)batch.add(String.format(Locale.ROOT,"%032x",i));
        assertEquals(12,GalleryRules.parse(batch.toString()).size());
    }
    @Test public void galleryKeepsHomeAndIdleIndependent(){
        String id="0123456789abcdef0123456789abcdef";
        s.theme=ASTRA;s.saver=2;s.gallery(id,id,"");s.refresh();
        assertTrue(s.customHome());assertEquals("",s.idlePhoto());assertEquals("Орбита",s.idleName());
        s.gallery(id,"",id);assertFalse(s.customHome());assertEquals(id,s.idlePhoto());
        s.preview=0;assertEquals("",s.idlePhoto());s.previewKey(4);assertEquals(id,s.idlePhoto());
        s.gallery("",id,id);assertEquals("Astra",s.wallName());assertEquals("Орбита",s.idleName());
        m.show("look");s.menuIndex=5;assertEquals("gallery",s.action());m.show(s.action());
        assertEquals("pickPhoto",s.action());s.gallery(id,id,id);m.build();
        s.menuIndex=2;assertEquals("photo:"+id,s.action());
        s.photo=id;m.show("photo");assertEquals("samplePhoto",s.action());
        m.show("removePhoto");assertEquals("back",s.action());
    }
    @Test public void decodeLimitsAreAppliedBeforeReadingPixels(){
        assertEquals(0,GalleryRules.sample(0,720,"image/png"));
        assertEquals(0,GalleryRules.sample(14000,12000,"image/jpeg"));
        assertEquals(0,GalleryRules.sample(1920,1080,"text/html"));
        assertEquals(1,GalleryRules.sample(1920,1080,"image/webp"));
        assertEquals(4,GalleryRules.sample(7680,4320,"image/jpeg"));
        assertEquals(0,GalleryRules.sample(Integer.MAX_VALUE,Integer.MAX_VALUE,"image/png"));
    }
    @Test public void astraProtectsStarsButReflectsOnTheHorizon(){
        int[] pixels=new int[HorizonLight.W*HorizonLight.H];
        int star=HorizonLight.W*58+82,rim=HorizonLight.W*181+82;
        pixels[star]=pixels[rim]=0xffaabbff;
        byte[] weights=HorizonLight.material(pixels,true);
        assertEquals(0,(weights[star]&255));
        assertTrue(((weights[rim]&255))>140);
        assertTrue(((weights[rim]&255))<240);
    }
    @Test public void astraHasItsOwnPreferenceAndPreservesLegacyIds(){
        for(int i=0;i<ASTRA;i++){
            assertEquals(i,homeTheme(i,false));
            assertEquals(ASTRA,homeTheme(i,true));
        }
        s.theme=ASTRA;m.show("themes");
        assertEquals(6,s.menu.size());assertEquals("theme:5",s.action());
        for(int i=0;i<ASTRA;i++){
            s.move(0,1);assertEquals("theme:"+i,s.action());
        }
    }
    @Test public void logoAndCaptionRemainContinuousWhenExpansionReverses(){
        assertEquals(108,HorizonScene.iconOffset(465),0f);
        assertEquals(117.5f,HorizonScene.iconOffset(235),0f);
        for(int w=235;w<466;w++){
            assertTrue(Math.abs(HorizonScene.iconOffset(w+1)-HorizonScene.iconOffset(w))<.6f);
            assertTrue(Math.abs(HorizonScene.labelOpacity(w+1)-HorizonScene.labelOpacity(w))<.02f);
        }
    }
    @Test public void glassFollowsQualityAndChoice(){
        assertTrue(s.glassEnabled());s.quality=2;assertFalse(s.glassEnabled());
        s.quality=0;assertTrue(s.glassEnabled());s.glass=false;assertFalse(s.glassEnabled());
        m.show("look");s.menuIndex=3;assertEquals("glass",s.action());
    }
    @Test public void meterUsesActualStream(){
        assertEquals(0,s.volumeBars());s.max=15;s.volume=5;assertEquals(3,s.volumeBars());
        s.volume=15;assertEquals(8,s.volumeBars());s.muted=true;assertEquals(0,s.volumeBars());
    }
    @Test public void lineAlignedWithHeader(){
        float[] centers={639,1339,1512.5f,1659.5f,1783};
        for(int i=0;i<centers.length;i++){
            assertEquals(centers[i],HorizonScene.topCenter(i),0f);
            float half=HorizonScene.topSpan(i)*.5f;
            assertTrue(centers[i]-half>=INSET&&centers[i]+half<=1920-INSET);
        }
    }
    @Test public void redLightRecoloursHighlightsAndKeepsShadows(){
        s.dock.add(Item.app(YT,"YouTube"));
        assertTrue(s.light.aim(s));
        s.light.at(1);
        assertFalse(s.light.aim(s));
        assertEquals(0xffff1026,s.light.hue);
        int[] pixels=new int[HorizonLight.W*HorizonLight.H];
        Arrays.fill(pixels,0xff05070a);
        int i=pixels.length/2+80;
        pixels[i]=0xffaaffff;
        byte[] weights=HorizonLight.material(pixels,false);
        assertTrue(((weights[i]&255))>220);
        assertEquals(0,(weights[i+20]&255));
    }
    @Test public void logoAnchorsAreIndependentOfCaptions(){
        assertEquals(192f,HorizonLight.tileCenter(0,6,true),.01);
        assertEquals(192f+2*1544f/6,HorizonLight.tileCenter(2,6,true),.01);
        assertEquals(84+4.5f*1774/6-11,HorizonLight.tileCenter(4,6,false),.01);
        assertEquals(0xff12eaca,HorizonLight.pigment(Item.app(RHS,"RHS")));
    }
    @Test public void previewWrapsAndBackDoesNotChangeHomeOrSaver(){
        s.theme=3;s.saver=1;s.ambient=true;s.preview=0;
        assertFalse(s.previewKey(21));assertEquals(3,s.scene());
        assertFalse(s.previewKey(22));assertEquals(0,s.scene());
        assertFalse(s.previewKey(4));assertFalse(s.ambient);
        assertEquals(1,s.scene());assertEquals(3,s.theme);
    }
    @Test public void saverChoiceKeepsFocusAndHasSeparateMenu(){
        s.theme=4;s.row=1;s.col=3;m.show("look");
        s.menuIndex=4;assertEquals("savers",s.action());m.show(s.action());
        assertEquals(4,s.menu.size());assertEquals("preview0",s.action());
        s.ambient=true;s.preview=0;s.previewKey(22);assertTrue(s.previewKey(23));
        m.build();assertEquals(1,s.saver);assertEquals("preview1",s.action());
        m.back();assertEquals("savers",s.action());m.back();
        assertEquals(3,s.col);assertEquals(4,s.theme);assertFalse(s.ambient);
    }
    @Test public void interruptedLightMovesFromVisiblePosition(){
        s.dock.add(Item.app(YT,"YouTube"));
        s.dock.add(Item.app("ru.more.play","Okko"));
        s.light.aim(s);s.light.at(1);
        float left=s.light.center;
        s.col=1;s.refresh();s.light.aim(s);s.light.at(.4f);
        float mid=s.light.center;
        int colour=s.light.hue;
        assertTrue(mid>left);
        s.col=0;s.refresh();s.light.aim(s);s.light.at(0);
        assertEquals(colour,s.light.hue);
        assertEquals(mid,s.light.center,.001);
        s.light.at(1);
        assertEquals(left,s.light.center,.001);
    }
    @Test public void backgroundFollowsQualityAndContext(){
        s.dock.add(Item.app(YT,"YouTube"));
        s.cinema=true;s.light.aim(s);s.light.at(1);
        assertEquals(.36f,s.light.amount,.001);
        s.quality=2;s.light.aim(s);s.light.at(1);
        assertEquals(.36f,s.light.amount,.001);
        s.cinema=false;s.quality=0;s.light.aim(s);s.light.at(1);
        assertEquals(1,s.light.amount,.001);
        s.ambient=true;s.light.aim(s);s.light.at(1);
        assertEquals(0,s.light.amount,.001);
        s.ambient=false;s.row=2;s.light.aim(s);s.light.at(1);
        assertEquals(0,s.light.amount,.001);
    }
    @Test public void volumeInterruptsConnectionAndReturnsOnlyIfPending(){
        s.line.operation=event("vpn",5000);
        s.line.act("volume",100,MINT,.27f);
        assertEquals("volume",s.line.top(110,false).text);
        assertEquals("vpn",s.line.top(1800,false).text);
        assertNull(s.line.top(5000,false));
        s.line.operation=event("vpn",12000);
        s.line.act("volume",6000,MINT,.37f);
        s.line.operation=null;
        assertNull(s.line.top(8000,false));
    }
    @Test public void criticalBlocksOthersWithoutLosingState(){
        s.line.warning=event("offline",Long.MAX_VALUE);
        s.line.act("vol",20,MINT,.4f);
        s.line.critical=event("storage",Long.MAX_VALUE);
        assertEquals("storage",s.line.top(21,true).text);
        s.line.critical=null;
        assertEquals("vol",s.line.top(21,true).text);
        assertEquals("offline",s.line.top(2000,true).text);
    }
    @Test public void cinemaSuppressesOnlyInfo(){
        s.line.notify("usb",2000,MINT);
        s.line.notify("new",2200,MINT);
        assertEquals("usb",s.line.top(2400,false).text);
        assertNull(s.line.top(2400,true));
        assertNull(s.line.top(5000,false));
    }
    @Test public void rapidEventsHaveSingleDeadline(){
        for(int i=0;i<10000;i++)s.line.act("volume",i,MINT,i/10000f);
        assertEquals(.9999f,s.line.top(10500,false).level,.00001f);
        assertNull(s.line.top(11700,false));
    }
    @Test public void wifiSignalHysteresis(){
        assertEquals(-1,signal(4,-127));assertEquals(1,signal(-1,-88));
        assertEquals(2,signal(2,-69));assertEquals(3,signal(2,-65));
        assertEquals(3,signal(3,-71));assertEquals(4,signal(1,-43));
    }
    @Test public void weatherDayNightAndPrecipitation(){
        assertEquals("sun",weather(0,true,0));assertEquals("moon",weather(0,false,0));
        assertEquals("nightcloud",weather(2,false,15));assertEquals("heavy",weather(65,true,0));
        assertEquals("snow",weather(85,false,0));assertEquals("mix",weather(67,false,0));
        assertEquals("storm",weather(99,true,60));assertEquals("wind",weather(0,true,50));
        assertEquals("fog",weather(45,false,0));assertEquals("info",weather(-1,false,0));
    }
    @Test public void clockPhases(){
        assertEquals(4,period(0,540,1080));assertEquals(1,period(530,540,1080));
        assertEquals(2,period(730,540,1080));assertEquals(3,period(1110,540,1080));
        assertEquals(4,period(1400,540,1080));assertEquals(2,period(740,0,0));
    }
    @Test public void audioBands(){
        s.max=15;s.volume=0;assertEquals("sound0",s.sound());
        s.volume=1;assertEquals("sound1",s.sound());s.volume=8;assertEquals("sound2",s.sound());
        s.volume=15;assertEquals("sound3",s.sound());s.muted=true;assertEquals("sound4",s.sound());
    }
    @Test public void vpnTargetCannotInvertDuringWindowChange(){
        VpnRequest r=new VpnRequest();r.start(200,true);assertTrue(r.accepts("Disconnect"));
        assertTrue(r.accepts("Отключиться"));assertFalse(r.accepts("Connect"));assertFalse(r.accepts("Подключить"));
        r.sent();assertFalse(r.canClick(250));assertFalse(r.pending(25200));
        r.start(30000);assertFalse(r.accepts("Отключить"));assertTrue(r.accepts("Подключиться"));
    }
    @Test public void focusRestoredAcrossNestedMenus(){
        s.refresh();s.row=2;s.col=1;
        m.show("control");s.menuIndex=5;assertEquals("look",s.action());
        m.show("look");s.menuIndex=2;m.show("quality");s.menuIndex=1;
        m.back();assertEquals("quality",s.action());m.back();assertEquals("look",s.action());
        m.back();assertEquals("audio",s.action());assertEquals(1,s.col);
    }
    @Test public void catalogEdgesAndPartialLastPage(){
        for(int i=0;i<18;i++)s.apps.add(Item.app("pkg."+i,"App"));
        s.library=true;s.appIndex=14;s.move(0,1);assertEquals(17,s.appIndex);
        s.move(1,0);assertEquals(17,s.appIndex);s.move(0,-1);assertEquals(12,s.appIndex);
        s.appIndex=15;s.move(-1,0);assertEquals(15,s.appIndex);
    }
    @Test public void fallbackContainsNoFakeHistory(){
        s.refresh();assertEquals(4,s.extras.size());
        assertEquals("control",s.extras.get(0).key);
        s.row=3;s.col=3;s.media.add(new Item("watch:1","Title","App","film"));s.refresh();
        assertEquals(1,s.extras.size());assertEquals("watch:1",s.action());
    }
    @Test public void allDockSizesAndContinuousDpadAreBounded(){
        Random r=new Random(98);
        for(int n=0;n<=6;n++){
            s.dock.clear();for(int i=0;i<n;i++)s.dock.add(Item.app("pkg."+i,"App"));s.refresh();
            for(int i=0;i<3000;i++){
                int d=r.nextInt(4);s.move(d==0?-1:d==1?1:0,d==2?-1:d==3?1:0);
                assertTrue(s.row>=0&&s.row<=3&&s.col>=0&&s.col<s.count(s.row));assertNotNull(s.action());
            }
        }
    }
    @Test public void everyPanelOffersActions(){
        s.refresh();
        for(String p:new String[]{"control","input","sleep","diag","audio","network","look","quality","period","themes","vpn","weather","context","slot"}){
            m.show(p);assertFalse(s.menu.isEmpty());
            for(int i=0;i<s.menu.size();i++){assertEquals(s.menu.get(i).key,s.action());s.move(0,1);}
            m.back();assertTrue(s.panel.isEmpty());
        }
    }
    @Test public void qualityAndNoMotion(){
        assertEquals(FADE,s.duration(FADE));s.quality=2;assertTrue(s.duration(FADE)<100);
        s.motion=0;assertEquals(0,s.duration(REVEAL));
    }
}
