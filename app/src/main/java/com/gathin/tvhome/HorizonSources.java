package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.*;
import android.hardware.input.InputManager;
import android.media.*;
import android.media.tv.*;
import android.net.*;
import android.net.wifi.*;
import android.os.*;
import android.view.InputDevice;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;
import static com.gathin.tvhome.HorizonState.*;

/** Foreground subscriptions. Binder reads are coalesced before publishing to shared state. */
@SuppressWarnings("deprecation")
final class HorizonSources {
    private final Context app;
    private final HorizonState s;
    private final Handler h;
    private final Runnable changed;
    private final Config cfg;
    private final ConnectivityManager cm;
    private final VpnMonitor vpn;
    private final TvInputManager tv;
    private final AudioManager audio;
    private final InputManager inputs;
    private final SharedPreferences prefs;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private boolean running,first=true,registered,known;
    private int packageSequence=-1;
    private int epoch;
    private long lostAt;
    private final Runnable update=this::read;
    private final Runnable refreshApps=()->{packageSequence=-1;catalog();};
    HorizonSources(Context c,HorizonState state,Handler handler,Config config,SharedPreferences settings,Runnable listener){
        app=c.getApplicationContext();s=state;h=handler;cfg=config;prefs=settings;changed=listener;
        cm=app.getSystemService(ConnectivityManager.class);tv=app.getSystemService(TvInputManager.class);
        vpn=new VpnMonitor(cm,worker,h,s,changed);
        audio=app.getSystemService(AudioManager.class);inputs=app.getSystemService(InputManager.class);
    }
    private void schedule(){if(running&&!scheduled){scheduled=true;h.postDelayed(update,110);}}
    private boolean volumeScheduled;
    private final Runnable volumeRead=()->readLevel();
    private void volumeChanged(){
        if(!volumeScheduled&&running){volumeScheduled=true;h.postDelayed(volumeRead,25);}
    }
    private void readLevel(){
        volumeScheduled=false;
        int ticket=epoch;
        worker.execute(()->{
            try{
                int level=audio.getStreamVolume(AudioManager.STREAM_MUSIC),max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                boolean muted=audio.isStreamMute(AudioManager.STREAM_MUSIC);
                h.post(()->{
                    if(!running||epoch!=ticket||max<=0||s.volume==level&&s.muted==muted)return;
                    s.max=max;s.volume=level;s.muted=muted;
                    s.line.act(muted?"Без звука":"Громкость ТВ   "+s.volumeText(),SystemClock.elapsedRealtime(),MINT,muted?0:(float)level/max);
                    changed.run();
                });
            }catch(RuntimeException ignored){}
        });
    }
    private final BroadcastReceiver events=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if("package".equals(i.getScheme())){h.removeCallbacks(refreshApps);h.postDelayed(refreshApps,350);}
            else if("android.media.VOLUME_CHANGED_ACTION".equals(i.getAction())||"android.media.STREAM_MUTE_CHANGED_ACTION".equals(i.getAction()))volumeChanged();
            else {
                if(Intent.ACTION_SCREEN_ON.equals(i.getAction()))vpn.wake();
                schedule();
            }
        }
    };
    private final ConnectivityManager.NetworkCallback network=new ConnectivityManager.NetworkCallback(){
        @Override public void onAvailable(Network n){schedule();}
        @Override public void onLost(Network n){schedule();}
        @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities nc){schedule();}
    };
    private final TvInputManager.TvInputCallback sources=new TvInputManager.TvInputCallback(){
        @Override public void onInputAdded(String id){schedule();}
        @Override public void onInputRemoved(String id){schedule();}
        @Override public void onInputStateChanged(String id,int state){schedule();}
    };
    private final AudioDeviceCallback devices=new AudioDeviceCallback(){
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] infos){schedule();}
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] infos){schedule();}
    };
    private final InputManager.InputDeviceListener gamepad=new InputManager.InputDeviceListener(){
        public void onInputDeviceAdded(int id){schedule();}
        public void onInputDeviceRemoved(int id){schedule();}
        public void onInputDeviceChanged(int id){schedule();}
    };
    // On API 26-32 the platform has no exported flag for dynamically registered receivers.
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void listen(IntentFilter filter){
        // Ignore all broadcast extras. A broadcast can only cause a coalesced re-read from Android.
        if(Build.VERSION.SDK_INT>=33)app.registerReceiver(events,filter,Context.RECEIVER_EXPORTED);
        else app.registerReceiver(events,filter);
        registered=true;
    }
    void start(){
        if(running)return;
        running=true;
        vpn.start();
        IntentFilter f=new IntentFilter();
        for(String a:new String[]{Intent.ACTION_TIME_TICK,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,Intent.ACTION_SCREEN_ON,WifiManager.RSSI_CHANGED_ACTION,WifiManager.WIFI_STATE_CHANGED_ACTION,
            WifiManager.NETWORK_STATE_CHANGED_ACTION,PowerManager.ACTION_POWER_SAVE_MODE_CHANGED,AudioManager.ACTION_AUDIO_BECOMING_NOISY,
            BluetoothAdapter.ACTION_STATE_CHANGED,BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED,BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
            "android.media.VOLUME_CHANGED_ACTION","android.media.STREAM_MUTE_CHANGED_ACTION"})f.addAction(a);
        try{
            listen(f);
            IntentFilter packages=new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
            packages.addAction(Intent.ACTION_PACKAGE_CHANGED);packages.addAction(Intent.ACTION_PACKAGE_REMOVED);packages.addDataScheme("package");listen(packages);
            IntentFilter drives=new IntentFilter(Intent.ACTION_MEDIA_MOUNTED);drives.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
            drives.addAction(Intent.ACTION_MEDIA_REMOVED);drives.addDataScheme("file");listen(drives);
        }catch(RuntimeException ignored){}
        try{cm.registerNetworkCallback(new NetworkRequest.Builder().removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),network,h);}catch(RuntimeException ignored){}
        try{tv.registerCallback(sources,h);}catch(RuntimeException ignored){}
        try{inputs.registerInputDeviceListener(gamepad,h);}catch(RuntimeException ignored){}
        try{audio.registerAudioDeviceCallback(devices,h);}catch(RuntimeException ignored){}
        read();
        if(packageSequence<0||s.apps.isEmpty())catalog();
        else {
            int old=packageSequence;
            worker.execute(()->{
                try{
                    ChangedPackages change=app.getPackageManager().getChangedPackages(old);
                    if(change!=null)h.post(refreshApps);
                }catch(RuntimeException ignored){h.post(refreshApps);}
            });
        }
    }
    void stop(){
        if(!running)return;
        running=false;epoch++;scheduled=false;volumeScheduled=false;h.removeCallbacks(volumeRead);
        vpn.stop();
        h.removeCallbacks(update);h.removeCallbacks(refreshApps);
        if(registered)app.unregisterReceiver(events);
        registered=false;
        try{cm.unregisterNetworkCallback(network);}catch(RuntimeException ignored){}
        try{tv.unregisterCallback(sources);}catch(RuntimeException ignored){}
        try{audio.unregisterAudioDeviceCallback(devices);}catch(RuntimeException ignored){}
        try{inputs.unregisterInputDeviceListener(gamepad);}catch(RuntimeException ignored){}
    }
    void checkVpn(){vpn.wake();}
    void close(){stop();worker.shutdownNow();}
    void adjust(int direction){
        try{audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,direction,0);volumeChanged();}
        catch(RuntimeException e){s.line.act("Звук управляется системой",SystemClock.elapsedRealtime(),WARN,-1);changed.run();}
    }
    private void catalog(){
        if(!running)return;
        int ticket=epoch;
        worker.execute(()->{
            Map<String,Item> all=new LinkedHashMap<>();
            int seq=-1;
            try{
                ChangedPackages changes=app.getPackageManager().getChangedPackages(0);
                seq=changes==null?0:changes.getSequenceNumber();
            }catch(RuntimeException ignored){}
            int sequence=seq;
            List<Item> favorite=new ArrayList<>();
            try{
                PackageManager pm=app.getPackageManager();
                for(String category:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER}){
                    for(ResolveInfo info:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category),0)){
                        String pkg=info.activityInfo.packageName;
                        if(all.containsKey(pkg)||!info.activityInfo.exported||pkg.equals(app.getPackageName())||
                            cfg.libraryExcludedApps.contains(pkg)||cfg.hiddenApps.contains(pkg)||pkg.matches("(?i).*(factory|autotest|facmenu).*"))continue;
                        String name=cfg.appLabels.get(pkg);
                        if(name==null)name=String.valueOf(info.loadLabel(pm));
                        all.put(pkg,Item.app(pkg,name));
                    }
                }
                String saved=prefs.getString("dock",null);
                Set<String> keys=new LinkedHashSet<>();
                if(saved!=null)keys.addAll(Arrays.asList(saved.split(",")));
                else {
                    Order order=Order.load(Order.file(app));
                    if(order!=null&&order.dock.equals(Order.dockKey(cfg.dockApps)))
                        for(String k:order.keys){if(keys.size()>=5)break;keys.add(k.split("/")[0]);}
                    keys.addAll(cfg.dockApps);keys.addAll(LibraryApps.load(app));keys.removeAll(LibraryApps.loadRemoved(app));
                }
                if(saved==null&&cfg.fillDock)keys.addAll(all.keySet());
                for(String pkg:keys)if(all.containsKey(pkg)&&favorite.size()<5)favorite.add(all.get(pkg));
            }catch(RuntimeException ignored){return;}
            h.post(()->{
                if(ticket!=epoch||!running)return;
                packageSequence=sequence;
                s.apps.clear();s.apps.addAll(all.values());s.dock.clear();s.dock.addAll(favorite);
                s.dock.add(new Item("library","Приложения","Полный каталог","apps"));
                s.refresh();changed.run();
            });
        });
    }
    private static class Snapshot {
        boolean connected,wifi,wired,validated,netKnown,enabled,scanning,bt,a2dp,btConnecting,game,usb,power,muted,low;
        int level=-1,max,db=-127;
        String route="Аудиовыход ТВ",blue="Нет данных",storage="—";
        final List<Item> ports=new ArrayList<>();
    }
    @SuppressLint("MissingPermission")
    private Snapshot sample(){
        Snapshot n=new Snapshot();
        try{
            Network active=cm.getActiveNetwork();
            NetworkCapabilities a=cm.getNetworkCapabilities(active);
            n.connected=a!=null;
            n.validated=a!=null&&a.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            for(Network link:cm.getAllNetworks()){
                NetworkCapabilities caps=cm.getNetworkCapabilities(link);
                if(caps==null)continue;
                if(caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
                if(!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))continue;
                if(a==null||link.equals(active)||a.hasTransport(NetworkCapabilities.TRANSPORT_VPN)){
                    n.wired|=caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
                    n.wifi|=caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                }
            }
            n.netKnown=true;
            WifiManager wifi=app.getSystemService(WifiManager.class);
            if(wifi!=null){
                n.enabled=wifi.isWifiEnabled();
                WifiInfo info=wifi.getConnectionInfo();
                if(info!=null){
                    n.db=info.getRssi();
                    SupplicantState mode=info.getSupplicantState();
                    n.scanning=!n.connected&&n.enabled&&(mode==SupplicantState.SCANNING||mode==SupplicantState.ASSOCIATING||
                        mode==SupplicantState.AUTHENTICATING||mode==SupplicantState.FOUR_WAY_HANDSHAKE);
                }
            }
        }catch(RuntimeException ignored){}
        try{
            n.level=audio.getStreamVolume(AudioManager.STREAM_MUSIC);n.max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            n.muted=audio.isStreamMute(AudioManager.STREAM_MUSIC);
            n.a2dp=audio.isBluetoothA2dpOn();
            if(n.a2dp){
                n.route="Bluetooth-аудио";
                for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
                    if(d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP&&d.getProductName()!=null&&
                        d.getProductName().length()>0)n.route=d.getProductName().toString();
            } else if(audio.isWiredHeadsetOn())n.route="Наушники";
            else {
                MediaRouter router=app.getSystemService(MediaRouter.class);
                MediaRouter.RouteInfo route=router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO);
                String name=String.valueOf(route.getName());
                if(name.toUpperCase(Locale.ROOT).contains("HDMI"))n.route=name;
                else if(route.getDeviceType()==MediaRouter.RouteInfo.DEVICE_TYPE_TV)n.route="Динамики ТВ";
            }
        }catch(RuntimeException ignored){}
        try{
            BluetoothAdapter b=app.getSystemService(BluetoothManager.class).getAdapter();
            if(b!=null){
                boolean up=b.isEnabled();
                int state=b.getProfileConnectionState(BluetoothProfile.A2DP);
                n.bt=state==BluetoothAdapter.STATE_CONNECTED||b.getProfileConnectionState(BluetoothProfile.HEADSET)==BluetoothAdapter.STATE_CONNECTED;
                n.btConnecting=state==BluetoothAdapter.STATE_CONNECTING;
                n.blue=!up?"Выключен":n.btConnecting?"Подключение…":n.bt?"Устройство подключено":"Включён";
            }
        }catch(RuntimeException ignored){}
        if(n.a2dp)n.blue=n.route;
        try{
            for(int id:inputs.getInputDeviceIds()){
                InputDevice d=inputs.getInputDevice(id);
                if(d!=null&&!d.isVirtual()&&d.supportsSource(InputDevice.SOURCE_GAMEPAD))n.game=true;
            }
            n.power=app.getSystemService(PowerManager.class).isPowerSaveMode();
            for(android.os.storage.StorageVolume v:app.getSystemService(android.os.storage.StorageManager.class).getStorageVolumes())
                if(v.isRemovable()&&Environment.MEDIA_MOUNTED.equals(v.getState()))n.usb=true;
            File data=app.getFilesDir();
            long free=new StatFs(data.getAbsolutePath()).getAvailableBytes();
            n.low=free>0&&free<200L*1024*1024;
            n.storage=String.format(Locale.getDefault(),"Свободно %.1f ГБ",free/1073741824d);
        }catch(RuntimeException ignored){}
        try{
            for(TvInputInfo i:tv.getTvInputList()){
                if(!i.isPassthroughInput()||i.getParentId()!=null||i.isHidden(app)||Integer.valueOf(-1).equals(InputSources.mapped(cfg.inputSources,i.getId())))continue;
                CharSequence label=i.loadCustomLabel(app);
                if(label==null)label=i.loadLabel(app);
                String detail=tv.getInputState(i.getId())==TvInputManager.INPUT_STATE_CONNECTED?"Подключён":"Нет подтверждения сигнала";
                n.ports.add(new Item("port:"+i.getId(),label==null?"Вход":label.toString(),detail,"input"));
            }
        }catch(RuntimeException ignored){}
        return n;
    }
    private boolean scheduled;
    void read(){
        scheduled=false;
        if(!running)return;
        int ticket=epoch;
        worker.execute(()->{
            Snapshot n=sample();
            h.post(()->{if(running&&ticket==epoch)publish(n);});
        });
    }
    private void publish(Snapshot n){
        long now=SystemClock.elapsedRealtime();
        if(!first&&s.max>0&&n.max>0&&(s.volume!=n.level||s.muted!=n.muted))
            s.line.act(n.muted?"Без звука":"Громкость ТВ   "+Math.round(100f*n.level/n.max)+"%",now,MINT,n.muted?0:n.level/(float)n.max);
        if(!first&&n.a2dp!=s.a2dp)s.line.notify(n.a2dp?n.route:"Bluetooth-аудио отключено",now,MINT);
        if(!first&&!s.usb&&n.usb)s.line.notify("Накопитель подключён",now,MINT);
        if(known&&!s.online&&n.validated)s.line.notify("Интернет доступен",now,MINT);
        if(n.netKnown)known=true;
        s.volume=n.level;s.max=n.max;s.muted=n.muted;s.route=n.route;s.bluetooth=n.bt;s.a2dp=n.a2dp;
        s.blue=n.blue;s.btConnecting=n.btConnecting;s.usb=n.usb;s.game=n.game;s.power=n.power;s.storage=n.storage;s.low=n.low;
        s.inputs.clear();s.inputs.addAll(n.ports);s.netKnown=n.netKnown;
        s.scanning=n.scanning;s.online=n.validated;
        s.signal=n.wifi?signal(s.signal,n.db):-1;
        s.networkIcon=!n.netKnown?"info":n.wired?"lan":n.wifi?"wifi"+Math.max(0,s.signal):n.scanning?"wifi0":n.connected?"info":"offline";
        s.net=!n.netKnown?"Нет данных":n.wired?"Ethernet":n.wifi?"Wi-Fi":n.scanning?"Поиск сети…":n.connected?"Сеть":n.enabled?"Нет сети":"Wi-Fi выключен";
        if(n.netKnown&&!n.validated&&!n.scanning){
            if(lostAt==0){lostAt=now;h.postDelayed(update,2300);}
            if(now-lostAt>=2000)s.line.warning=new Pulse(n.connected?"Интернет не подтверждён":"Нет подключения","Откройте настройки сети",Long.MAX_VALUE,WARN,-1);
        }else {lostAt=0;s.line.warning=null;}
        if(n.low)s.line.critical=new Pulse("Мало места","Управление → Память",Long.MAX_VALUE,WARN,-1);
        else s.line.critical=null;
        first=false;changed.run();
    }
}
