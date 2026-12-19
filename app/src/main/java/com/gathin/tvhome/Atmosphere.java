package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.*;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.EditText;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static com.gathin.tvhome.HorizonState.*;

/** Native HOME controller. UI changes, menu stack and deadlines share the main looper. */
final class Atmosphere {
    private final MainActivity host;
    private final Config cfg;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private final HorizonState s=new HorizonState();
    private final HorizonMenus menus=new HorizonMenus(s);
    private final HorizonCanvas ui;
    private final HorizonSources sources;
    private final HorizonMedia media=new HorizonMedia();
    private final HorizonWeather weather;
    private final VpnRequest vpn=new VpnRequest();
    private final Map<Integer,String> keys,holds;
    private boolean running,held,armed,consume,dirty=true;
    private boolean wasOnline,closed;
    private static final int PICK_PHOTO=821;
    private final SharedPreferences.OnSharedPreferenceChangeListener pictureListener=(store,key)->{
        if(GalleryRules.INDEX.equals(key))reloadPictures();
    };
    private void reloadPictures(){
        if(closed)return;
        s.gallery(prefs.getString(GalleryRules.INDEX,""),prefs.getString(GalleryRules.HOME,""),
                prefs.getString(GalleryRules.IDLE,""));
        dirty=true;
        if(running)update();
    }
    private void pickPhoto(){
        if(s.importing)return;
        if(s.photos.size()>=GalleryRules.LIMIT){message("Галерея заполнена. Удалите одно фото",WARN);return;}
        for(String action:new String[]{Intent.ACTION_OPEN_DOCUMENT,Intent.ACTION_GET_CONTENT}){
            Intent pick=new Intent(action).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
                    .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/jpeg","image/png","image/webp"})
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{host.startActivityForResult(pick,PICK_PHOTO);return;}
            catch(android.content.ActivityNotFoundException|SecurityException unavailable){ /* try another picker */ }
        }
        show("fromPC");message("Проводник недоступен. Используйте ПК",WARN);
    }
    void pictureResult(int request,int result,Intent data){
        if(request!=PICK_PHOTO||result!=android.app.Activity.RESULT_OK||data==null)return;
        Uri uri=data.getData();
        if(uri==null||!"content".equals(uri.getScheme())||s.importing){message("Не удалось открыть фото",WARN);return;}
        s.importing=true;
        Context app=host.getApplicationContext();
        PictureStore.WORK.execute(()->{
            String status;
            try(java.io.InputStream stream=app.getContentResolver().openInputStream(uri)){
                status=PictureStore.add(app,stream,false);
            }catch(Exception|OutOfMemoryError error){status="invalid";}
            final String response=status;
            h.post(()->{
                if(closed)return;
                s.importing=false;reloadPictures();
                boolean ok="added".equals(response);
                if(ok&&"gallery".equals(s.panel))s.menuIndex=2;
                message(ok?"Фото добавлено":"full".equals(response)?"Галерея заполнена":"Нужен JPG, PNG или WebP до 20 МБ",ok?MINT:WARN);
            });
        });
    }
    private void usePhoto(boolean home,boolean idle){
        if(!s.photos.contains(s.photo))return;
        SharedPreferences.Editor e=prefs.edit();
        if(home){s.showAstra=false;s.theme=savedTheme();e.putString(GalleryRules.HOME,s.photo);}
        if(idle)e.putString(GalleryRules.IDLE,s.photo);
        e.apply();menus.clear();reloadPictures();ui.change(false);
        message(home&&idle?"Обои и заставка обновлены":home?"Обои обновлены":"Заставка обновлена",MINT);
    }
    private void deletePhoto(){
        String id=s.photo;
        Context app=host.getApplicationContext();
        menus.back();menus.back();update();
        PictureStore.WORK.execute(()->{
            try{PictureStore.remove(app,id);}
            catch(Exception error){h.post(()->{if(!closed)message("Не удалось удалить фото",WARN);});}
        });
    }
    private int lastTop,lastHeader,lastContent;
    private long lastMinute=-1,deadline;
    private int lastPhase=-1;
    private String lastClock="";
    private Pulse previous;
    private final Runnable expire=this::update;
    private final Runnable idle=()->ambient(true);
    private final Runnable wake=()->ambient(false);
    private final Runnable sleep=this::sleep;
    private final Runnable longPress=this::hold;
    private String pressedAction;
    Atmosphere(MainActivity a,Config config){
        host=a;cfg=config;prefs=a.getSharedPreferences("atmosphere",Context.MODE_PRIVATE);
        // Version 8.0 accepts only indices 0..4. Keep its value for rollback.
        s.theme=savedTheme();
        prefs.registerOnSharedPreferenceChangeListener(pictureListener);
        reloadPictures();
        s.motion=prefs.getInt("motion",1);s.period=prefs.getInt("period",0);
        s.quality=prefs.getInt("quality",1);s.clock=prefs.getInt("format",0);s.cinema=prefs.getBoolean("cinema",false);
        s.saver=clamp(prefs.getInt("astralume.saver",0),SAVERS.length);
        s.glass=prefs.getBoolean("glass",true);
        s.lastInput=prefs.getString("lastInput","");
        keys=RemoteKeys.parseAppKeys(cfg.appKeys);holds=RemoteKeys.parseHoldAppKeys(cfg.appKeys);
        ui=new HorizonCanvas(a,s);host.setContentView(ui.root);ui.root.requestFocus();
        weather=new HorizonWeather(prefs,h,s,()->{lastMinute=-1;update();});
        sources=new HorizonSources(a,s,h,cfg,prefs,this::update);
        intent(a.getIntent(),false);
    }
    private int savedTheme(){
        return homeTheme(prefs.getInt("theme",0),prefs.getBoolean("astralume.sky",!prefs.contains("theme")));
    }
    void intent(Intent i,boolean again){
        if(i==null)return;
        String action=i.getAction();
        // Nonpersistent A/B view, reset on a regular HOME. Never modify saved settings for a benchmark.
        if(i.hasCategory(Intent.CATEGORY_HOME)){
            s.showAstra=i.getBooleanExtra("com.gathin.tvhome.preview.ASTRA",false);
            s.theme=s.showAstra?ASTRA:savedTheme();
            s.glass=i.getBooleanExtra("com.gathin.tvhome.preview.GLASS",prefs.getBoolean("glass",true));
            if(i.hasExtra("com.gathin.tvhome.preview.GLASS")){
                ui.report();
                menus.clear();s.library=false;s.row=1;s.col=s.selected=0;s.ambient=false;s.preview=-1;
                android.util.Log.i("HorizonPerf","glass="+s.glassEnabled()+" quality="+s.quality+" motion="+s.motion);
            }
        }
        if(MainActivity.ACTION_VIEW_INPUTS.equals(action)){menus.clear();menus.show("input");}
        else if(MainActivity.ACTION_APP_LIBRARY.equals(action)){menus.clear();s.library=true;}
        else if(MainActivity.ACTION_LAUNCHER_SETTINGS.equals(action)){menus.clear();menus.show("control");}
        else if(again&&i.hasCategory(Intent.CATEGORY_HOME)){
            if(running||s.ambient){menus.clear();s.library=false;s.row=1;s.col=s.selected=0;ambient(false);}
        }
        // A temporary HOME scene for the device check. No preference writes or remote actions.
        if(i.hasCategory(Intent.CATEGORY_HOME)&&i.hasExtra("com.gathin.tvhome.preview.SAVER")){
            int choice=i.getIntExtra("com.gathin.tvhome.preview.SAVER",-1);
            if(choice>=0&&choice<SAVERS.length){
                ambient(true);s.demo=choice;
            }
        }
        dirty=true;update();
    }
    void resume(){
        running=true;lastMinute=-1;dirty=true;
        if(s.waiting)AmneziaConnectService.resumed(vpn);
        ui.visible(true);sources.start();weather.read();
        if(deadline>0&&deadline<=SystemClock.elapsedRealtime())sleep();
        else resetIdle();
        update();media.refresh(host.getApplicationContext(),h,ui,this::update);
    }
    void pause(){
        running=false;cancelPress();h.removeCallbacks(expire);h.removeCallbacks(idle);
        h.removeCallbacks(wake);h.removeCallbacks(sleep);
        s.samplePhoto="";s.demo=s.preview=-1;s.ambient=false;ui.visible(false);sources.stop();media.stop();RemoteKeys.release(host);
    }
    void close(){closed=true;prefs.unregisterOnSharedPreferenceChangeListener(pictureListener);pause();AmneziaConnectService.cancel(vpn);weather.close();media.close();sources.close();ui.close();h.removeCallbacksAndMessages(null);}
    void trim(){ui.trim();}
    void cancelPress(){armed=held=consume=s.pressed=false;h.removeCallbacks(longPress);}
    private void resetIdle(){
        h.removeCallbacks(idle);
        if(running&&!s.ambient&&cfg.homeIdleClockMinutes>0)h.postDelayed(idle,60000L*cfg.homeIdleClockMinutes);
    }
    private void ambient(boolean value){
        s.samplePhoto="";s.demo=s.preview=-1;s.ambient=value;s.idleSince=SystemClock.elapsedRealtime();h.removeCallbacks(wake);
        if(value){menus.clear();s.library=false;h.postDelayed(wake,20*60000L);}
        resetIdle();dirty=true;update();
        if(value&&s.motion!=0&&s.quality!=2){
            ui.layers[2].setAlpha(.25f);ui.layers[2].animate().alpha(1).setDuration(s.duration(FADE)).start();
        }
    }
    private void sleep(){deadline=0;ambient(true);}
    private void clock(){
        LocalDateTime t=LocalDateTime.now();
        boolean full=s.clock==1||s.clock==0&&android.text.format.DateFormat.is24HourFormat(host);
        Locale locale=host.getResources().getConfiguration().getLocales().get(0);
        s.time=DateTimeFormatter.ofPattern(full?"HH:mm":"h:mm a",locale).format(t);
        s.date=DateTimeFormatter.ofPattern("EEEE, d MMMM",locale).format(t);
        s.date=s.date.substring(0,1).toUpperCase(locale)+s.date.substring(1);
        s.shift=(t.getMinute()*5%13)-6;
        weather.read();weather.refresh(false);
        s.phase=s.period==0?period(t.getHour()*60+t.getMinute(),weather.sunrise,weather.sunset):s.period==5?0:s.period;
    }
    private void update(){
        if(!running)return;
        long now=s.now=SystemClock.elapsedRealtime();
        long minute=System.currentTimeMillis()/60000;
        String zone=ZoneId.systemDefault().getId();
        if(minute!=lastMinute||!zone.equals(lastClock)){clock();lastMinute=minute;lastClock=zone;}
        if(s.online&&!wasOnline&&!s.weatherValid)weather.refresh(true);
        wasOnline=s.online;
        if(s.waiting){
            if(vpn.dispatched()&&s.vpnKnown&&s.vpn!=s.disconnect){
                s.waiting=false;s.vpnError="";s.line.act(s.vpn?"VPN подключён":"VPN отключён",now,MINT,-1);
            }else if(!vpn.pending(now)){
                s.waiting=false;s.vpnError=s.disconnect?"VPN не отключён":"VPN не подключён";
            }
            if(!s.waiting){AmneziaConnectService.cancel(vpn);vpn.clear();}
        }
        if(!s.waiting&&s.vpnKnown&&s.vpn!=s.disconnect)s.vpnError="";
        if(s.line.warning!=null&&"vpn".equals(s.line.warning.action))s.line.warning=null;
        if(!s.vpnError.isEmpty()&&s.line.warning==null&&!s.waiting&&s.vpnKnown)
            s.line.warning=new Pulse(s.vpnError,"vpn",Long.MAX_VALUE,WARN,-1);
        String op=s.waiting?s.vpnLabel():s.btConnecting?"Подключение Bluetooth":s.scanning?"Поиск сети":"";
        if(op.isEmpty()){s.line.operation=null;}
        else if(s.line.operation==null||!op.equals(s.line.operation.text)){
            s.line.operation=new Pulse(op,"",now+VpnRequest.TIMEOUT,MINT,-1);
        }
        s.minutes=(int)Math.max(0,(deadline-now+59999)/60000);
        s.sleep=s.minutes==0?"Выключен":s.minutes+" мин";
        if(deadline>0){
            h.removeCallbacks(sleep);h.postDelayed(sleep,Math.max(1,deadline-now));
            if(s.minutes==1&&(s.line.info==null||!"До заставки меньше минуты".equals(s.line.info.text)))s.line.notify("До заставки меньше минуты",now,WARN);
        }
        s.source="Выбор входа";
        for(Item i:s.inputs)if(i.key.equals(s.lastInput))s.source="Последний · "+i.name;
        s.refresh();menus.build();
        ui.syncLight(s.ambient);
        Pulse top=s.line.top(now,s.cinema);
        h.removeCallbacks(expire);
        long next=60050-System.currentTimeMillis()%60000;
        if(top!=null&&top.until<Long.MAX_VALUE)next=Math.min(next,top.until-now+10);
        if(s.waiting)next=Math.min(next,vpn.remaining(now)+20);
        h.postDelayed(expire,Math.max(20,next));
        ui.progress(top!=null&&top==s.line.operation);
        boolean full=dirty||lastPhase!=s.phase||s.ambient;
        if(full||previous!=top&&((previous!=null&&previous.color==WARN)||(top!=null&&top.color==WARN)))ui.redraw(0);
        int a=Objects.hash(s.vpnKnown,s.vpn,s.waiting,s.networkIcon,s.online,s.volume,s.muted,s.max,s.minutes,s.game,s.usb,s.power,s.bluetooth,s.a2dp,s.cinema,s.library,s.panel,top);
        int b=Objects.hash(s.time,s.date,s.temp,s.city,s.weather,s.weatherValid,s.stale,s.weatherEnabled,s.route,s.panel,s.volume,s.max,s.muted,s.library,top);
        int c=Objects.hash(s.vpnLabel(),s.sound(),s.volume,s.max,s.muted,s.route,s.source,s.sleep,s.apps.size(),s.dock,s.media,s.library,s.theme,s.cinema);
        if(full||a!=lastTop)ui.redraw(1);
        if(full||b!=lastHeader)ui.redraw(2);
        if(full||c!=lastContent)ui.redraw(3);
        if(full||!s.panel.isEmpty())ui.redraw(4);
        ui.redraw(5);
        lastPhase=s.phase;previous=top;lastTop=a;lastHeader=b;lastContent=c;dirty=false;
        describe();
    }
    private void describe(){
        String label=s.action();
        if(s.ambient)label=s.time;
        else if(!s.panel.isEmpty()&&!s.menu.isEmpty())label=s.menu.get(s.menuIndex).name;
        else if(s.library&&!s.apps.isEmpty())label=s.apps.get(s.appIndex).name;
        else if(s.row==1&&s.target()!=null)label=s.target().name;
        else if(s.row==2)label=s.quick.get(s.col).name;
        else if(s.row==3)label=s.extras.get(s.col).name;
        if(!s.ambient&&"toggle".equals(s.action()))label="VPN · "+s.vpnLabel();
        ui.root.setContentDescription("Astralume · "+label);
    }
    private void show(String page){menus.show(page);ui.change(true);update();}
    void back(){
        if(s.ambient)ambient(false);
        else if(!s.panel.isEmpty())menus.back();
        else if(s.library)s.library=false;
        else {s.row=1;s.col=s.selected;}
        ui.change(!s.panel.isEmpty());update();
    }
    private void hold(){
        if(!armed||!s.action().equals(pressedAction))return;
        held=true;s.pressed=false;
        String key=s.action();
        if("toggle".equals(key))openApp(VpnRequest.PACKAGE);
        else if(s.panel.isEmpty()&&(s.library||s.row==1)&&key.contains("."))context(key);
        else if(s.panel.isEmpty())show("control");
        else {held=false;ui.redraw(4);}
    }
    private void context(String key){
        for(Item a:s.apps)if(a.key.equals(key)){
            s.contextKey=key;s.contextTitle=key.equals(RHS)?"Приложение":a.name;
            show("context");return;
        }
    }
    boolean key(KeyEvent e){
        int k=e.getKeyCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        if(!running)return false;
        if(down){HomeKeyService.keyOnHome();resetIdle();}
        if(k>=1000&&RemoteKeys.handle(host,e,keys.get(k),holds.get(k)))return true;
        if(k==KeyEvent.KEYCODE_VOLUME_UP||k==KeyEvent.KEYCODE_VOLUME_DOWN||k==KeyEvent.KEYCODE_VOLUME_MUTE){
            if(down&&(k!=KeyEvent.KEYCODE_VOLUME_MUTE||e.getRepeatCount()==0))sources.adjust(k==24?AudioManager.ADJUST_RAISE:k==25?AudioManager.ADJUST_LOWER:AudioManager.ADJUST_TOGGLE_MUTE);
            return true;
        }
        if(s.ambient){
            if(down&&e.getRepeatCount()==0){
                if(s.preview>=0){
                    if(s.previewKey(k)){
                        s.userIdle="";
                        prefs.edit().remove(GalleryRules.IDLE).putInt("astralume.saver",s.saver).apply();
                    }
                    consume=true;dirty=true;resetIdle();update();
                }else{ambient(false);consume=true;}
            }
            return true;
        }
        if(consume){if(!down)consume=false;return true;}
        if(k==KeyEvent.KEYCODE_BACK||k==KeyEvent.KEYCODE_ESCAPE){
            if(!down&&!e.isCanceled())back();return true;
        }
        if(k==KeyEvent.KEYCODE_MENU||k==KeyEvent.KEYCODE_SETTINGS){
            if(!down&&!e.isCanceled()){
                if(!s.panel.isEmpty())back();
                else if(s.library&&s.action().contains("."))context(s.action());
                else show("control");
            }
            return true;
        }
        if(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||k==KeyEvent.KEYCODE_NUMPAD_ENTER){
            if(down&&e.getRepeatCount()==0){
                armed=true;held=false;s.pressed=true;pressedAction=s.action();ui.redraw(1,2,3,4);
                h.postDelayed(longPress,560);
            }else if(!down){
                boolean activate=armed&&!held&&!e.isCanceled()&&s.action().equals(pressedAction);cancelPress();
                if(activate)action(s.action());else ui.redraw(1,2,3,4);
            }
            return true;
        }
        if(k>=19&&k<=22){
            if(!down)return true;
            s.line.dismissed=s.line.top(s.now,s.cinema);
            ui.redraw(5);
            cancelPress();
            if(!s.panel.isEmpty()&&!s.panel.equals("savers")&&k==21){if(e.getRepeatCount()==0)back();return true;}
            if(!s.panel.isEmpty()&&!s.panel.equals("savers")&&k==22){if(e.getRepeatCount()==0&&Arrays.asList("control","look","diag","network").contains(s.panel))action(s.action());return true;}
            if(s.panel.equals("savers")&&(k==21||k==22)){
                s.menuIndex=(s.menuIndex+(k==21?SAVERS.length-1:1))%SAVERS.length;ui.redraw(4);describe();return true;
            }
            int oldRow=s.row,oldCol=s.col,oldApp=s.appIndex,oldMenu=s.menuIndex;
            s.move(k==21?-1:k==22?1:0,k==19?-1:k==20?1:0);
            if(oldRow==s.row&&oldCol==s.col&&oldApp==s.appIndex&&oldMenu==s.menuIndex){
                ui.redraw(1,2,3,4);return true;
            }
            if(s.panel.isEmpty())ui.change(false,oldRow==1&&s.row==1&&!s.library);else ui.redraw(4);
            describe();return true;
        }
        return false;
    }
    private void message(String text,int color){s.line.act(text,SystemClock.elapsedRealtime(),color,-1);update();}
    private void start(Intent intent){
        if(intent!=null)try{
            host.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }catch(RuntimeException ignored){}
        message("Действие недоступно",WARN);
    }
    private void settings(String action){start(SystemSettings.intent(host,action));}
    private Intent appIntent(String pkg){
        android.content.pm.PackageManager pm=host.getPackageManager();
        Intent i=pm.getLeanbackLaunchIntentForPackage(pkg);
        if(i==null)i=pm.getLaunchIntentForPackage(pkg);
        return LaunchActions.select(pkg,cfg.launchActions,i,(p,a)->{
            Intent wanted=LaunchActions.intent(p,a);return wanted.resolveActivity(pm)!=null?wanted:null;
        });
    }
    private void openApp(String pkg){
        String input=LaunchActions.inputId(cfg.launchActions.get(pkg));
        if(input!=null){host.atmosphereInput(input);return;}
        Intent i=appIntent(pkg);
        launch(i);
    }
    private void launch(Intent i){
        if(i!=null)ui.animate(3,s.duration(190),v->{s.launch=v>=1?-1:v;ui.redraw(0,5);});
        start(i);
    }
    private void toggleVpn(){
        if(s.waiting)return;
        Intent i=appIntent(VpnRequest.PACKAGE);
        if(i==null){message("AmneziaVPN не установлена",WARN);return;}
        if(!s.vpnKnown){message("Состояние VPN неизвестно",WARN);return;}
        if(!AmneziaConnectService.available()){
            new AlertDialog.Builder(host).setTitle(R.string.vpn_helper_name)
                .setMessage(R.string.vpn_setup)
                .setPositiveButton(R.string.vpn_accessibility,(d,w)->settings(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                .setNegativeButton(R.string.vpn_manual,(d,w)->start(i)).show();
            return;
        }
        s.waiting=true;s.disconnect=s.vpn;s.vpnError="";s.line.operation=null;
        vpn.start(SystemClock.elapsedRealtime(),s.disconnect);
        s.line.user=null;
        update();
        if(AmneziaConnectService.sendAction(vpn)){sources.checkVpn();return;}
        if(!AmneziaConnectService.arm(vpn,ui.root)){
            vpn.clear();s.waiting=false;
            message("Удерживайте ОК для AmneziaVPN",WARN);return;
        }
        try{host.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION));}
        catch(RuntimeException ex){AmneziaConnectService.cancel(vpn);vpn.clear();update();}
    }
    private void chooseCity(){
        EditText field=new EditText(host);field.setSingleLine(true);field.setText(s.city);field.selectAll();
        new AlertDialog.Builder(host).setTitle("Город для прогноза").setView(field)
            .setPositiveButton("Сохранить",(d,w)->{
                String name=field.getText().toString().trim();
                if(name.length()>1&&name.length()<=60){weather.city(name);lastMinute=-1;update();}
            }).setNegativeButton("Отмена",null).show();
    }
    private void favorite(int slot){
        Item target=null;
        for(Item i:s.apps)if(i.key.equals(s.contextKey))target=i;
        if(target==null||s.dock.isEmpty()){back();return;}
        List<Item> next=new ArrayList<>(s.dock);Item library=next.remove(next.size()-1);
        int old=-1;for(int j=0;j<next.size();j++)if(next.get(j).key.equals(target.key))old=j;
        if(slot<0){if(old>=0)next.remove(old);}
        else if(slot>=next.size()){if(old>=0)next.remove(old);next.add(target);}
        else if(old>=0)Collections.swap(next,old,slot);
        else next.set(slot,target);
        List<String> ids=new ArrayList<>();for(Item item:next)ids.add(item.key);
        prefs.edit().putString("dock",String.join(",",ids)).apply();
        next.add(library);s.dock.clear();s.dock.addAll(next);
        menus.clear();s.refresh();message("Избранное обновлено",MINT);
    }
    private void action(String k){
        switch(k){
            case "pickPhoto":pickPhoto();return;
            case "photoWall":usePhoto(true,false);return;
            case "photoIdle":usePhoto(false,true);return;
            case "photoBoth":usePhoto(true,true);return;
            case "deletePhoto":deletePhoto();return;
            case "samplePhoto":
                s.samplePhoto=s.photo;s.ambient=true;s.idleSince=SystemClock.elapsedRealtime();
                dirty=true;resetIdle();update();return;
            case "toggle":toggleVpn();break;
            case "locations":openApp(VpnRequest.PACKAGE);break;
            case "louder":sources.adjust(AudioManager.ADJUST_RAISE);break;
            case "quieter":sources.adjust(AudioManager.ADJUST_LOWER);break;
            case "mute":sources.adjust(AudioManager.ADJUST_TOGGLE_MUTE);break;
            case "wifi":settings(Settings.ACTION_WIFI_SETTINGS);break;
            case "bluetooth":settings(Settings.ACTION_BLUETOOTH_SETTINGS);break;
            case "settings":settings(Settings.ACTION_SETTINGS);break;
            case "picture":settings(Settings.ACTION_DISPLAY_SETTINGS);break;
            case "soundsettings":settings(Settings.ACTION_SOUND_SETTINGS);break;
            case "vpnsettings":settings(Settings.ACTION_VPN_SETTINGS);break;
            case "storage":settings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS);break;
            case "files":openApp("com.cultraview.newfilemanager");break;
            case "live":host.atmosphereInput(null);break;
            case "classic":prefs.edit().putBoolean("classic",true).apply();host.recreate();return;
            case "city":chooseCity();break;
            case "weatherToggle":if(s.city.isEmpty()){chooseCity();return;}weather.toggle();lastMinute=-1;break;
            case "refresh":weather.refresh(true);break;
            case "retry":sources.read();weather.refresh(true);break;
            case "library":s.library=true;s.appIndex=0;break;
            case "ambient":ambient(true);return;
            case "cinema":s.cinema=!s.cinema;dirty=true;prefs.edit().putBoolean("cinema",s.cinema).apply();break;
            case "glass":s.glass=!s.glass;dirty=true;prefs.edit().putBoolean("glass",s.glass).apply();break;
            case "motion":s.motion=(s.motion+1)%3;prefs.edit().putInt(k,s.motion).apply();break;
            case "format":s.clock=(s.clock+1)%3;prefs.edit().putInt(k,s.clock).apply();lastMinute=-1;break;
            case "back":back();return;
            case "open":openApp(s.contextKey);break;
            case "details":start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+s.contextKey)));break;
            case "remove":favorite(-1);break;
            default:
                if(k.startsWith("photo:")){
                    s.photo=k.substring(6);show("photo");return;
                }else if(k.startsWith("preview")){
                    s.preview=clamp(Integer.parseInt(k.substring(7)),SAVERS.length);
                    s.ambient=true;s.idleSince=SystemClock.elapsedRealtime();dirty=true;resetIdle();update();return;
                }else if(k.startsWith("port:")){
                    ui.animate(3,s.duration(190),v->{s.launch=v>=1?-1:v;ui.redraw(0,5);});
                    s.lastInput=k;prefs.edit().putString("lastInput",k).apply();host.atmosphereInput(k.substring(5));
                }else if(k.startsWith("watch:"))launch(media.links.get(k));
                else if(k.startsWith("timer")){
                    int value=Integer.parseInt(k.substring(5));
                    h.removeCallbacks(sleep);deadline=value==0?0:SystemClock.elapsedRealtime()+60000L*value;
                    s.line.act(value==0?"Таймер выключен":"Заставка через "+value+" мин",SystemClock.elapsedRealtime(),MINT,value/90f);
                    menus.back();
                }else if(k.startsWith("slot:"))favorite(Integer.parseInt(k.substring(5)));
                else if(k.contains(":")){
                    String[] pair=k.split(":");int v=Integer.parseInt(pair[1]);
                    if(pair[0].equals("theme"))s.theme=v;
                    else if(pair[0].equals("period"))s.period=v;
                    else if(pair[0].equals("quality"))s.quality=v;
                    SharedPreferences.Editor choice=prefs.edit();
                    if(pair[0].equals("theme")){
                        s.showAstra=false;s.userWall="";
                        choice.remove(GalleryRules.HOME).putBoolean("astralume.sky",v==ASTRA);
                        if(v!=ASTRA)choice.putInt("theme",v);
                    }else choice.putInt(pair[0],v);
                    choice.apply();dirty=true;lastMinute=-1;
                    s.line.act(s.wallName()+"  ·  "+QUALITY[s.quality],SystemClock.elapsedRealtime(),MINT,-1);
                }else if(k.contains("."))openApp(k);else {show(k);return;}
        }
        ui.change(false);update();
    }
}
