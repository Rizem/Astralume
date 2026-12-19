package com.gathin.tvhome;

import android.content.SharedPreferences;
import android.os.Handler;
import java.io.*;
import java.net.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.*;
import org.json.*;

/** Only user-specified city names and coarse coordinates go to Open-Meteo. */
final class HorizonWeather {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final SharedPreferences prefs;
    private final Handler main;
    private final HorizonState s;
    private final Runnable changed;
    private volatile int generation;
    private boolean busy;
    private long lastTry;
    int sunrise=420,sunset=1140;
    private static final DateTimeFormatter HM=DateTimeFormatter.ofPattern("HH:mm");
    HorizonWeather(SharedPreferences p,Handler h,HorizonState state,Runnable update){
        prefs=p;main=h;s=state;changed=update;
        s.city=p.getString("city","");
        s.weatherEnabled=!s.city.isEmpty()&&p.getBoolean("weather",false);
        read();
    }
    private static JSONObject query(String address)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
        c.setConnectTimeout(5500);c.setReadTimeout(6500);c.setInstanceFollowRedirects(false);
        try(InputStream stream=c.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int n;
            while((n=stream.read(buffer))!=-1){if(bytes.size()+n>131072)throw new IOException();bytes.write(buffer,0,n);}
            return new JSONObject(bytes.toString("UTF-8"));
        }finally{c.disconnect();}
    }
    private static LocalDateTime time(long sec){return LocalDateTime.ofInstant(Instant.ofEpochSecond(sec),ZoneId.systemDefault());}
    private static int minute(LocalDateTime dt){return dt.getHour()*60+dt.getMinute();}
    void read(){
        long stamp=prefs.getLong("stamp",0),age=System.currentTimeMillis()-stamp;
        s.stale=stamp>0&&age>5400000&&age<=86400000;s.weatherValid=false;s.forecast="";sunrise=420;sunset=1140;
        s.weatherNote=s.weatherEnabled?"Нет свежих данных":"Погода выключена";
        if(!s.weatherEnabled||age<0||age>86400000)return;
        try{
            JSONObject obj=new JSONObject(prefs.getString("forecast","{}"));
            JSONObject current=obj.getJSONObject("current"),daily=obj.getJSONObject("daily"),hours=obj.getJSONObject("hourly");
            LocalDateTime now=LocalDateTime.now();
            int day=0;
            if(time(daily.getJSONArray("sunrise").getLong(1)).toLocalDate().equals(now.toLocalDate()))day=1;
            LocalDateTime rise=time(daily.getJSONArray("sunrise").getLong(day)),set=time(daily.getJSONArray("sunset").getLong(day));
            if(rise.toLocalDate().equals(now.toLocalDate())){sunrise=minute(rise);sunset=minute(set);}
            s.temperature=(int)Math.round(current.getDouble("temperature_2m"));
            s.temp=(s.temperature>0?"+":"")+s.temperature+"°";
            s.weather=HorizonState.weather(current.getInt("weather_code"),now.isAfter(rise)&&now.isBefore(set),current.getDouble("wind_speed_10m"));
            s.weatherNote="Обновлено в "+HM.format(time(stamp/1000))+(s.stale?"  ·  кэш":"");
            StringBuilder next=new StringBuilder();
            JSONArray t=hours.getJSONArray("time");
            for(int i=0;i<t.length()&&next.length()<42;i++){
                LocalDateTime dt=time(t.getLong(i));
                if(!dt.isAfter(now))continue;
                if(next.length()>0)next.append("     ");
                next.append(HM.format(dt)).append("  ").append(Math.round(hours.getJSONArray("temperature_2m").getDouble(i))).append("°");
                if(next.length()>26)break;
            }
            s.forecast="Ощущается как "+Math.round(current.getDouble("apparent_temperature"))+"°|Влажность "+
                current.getInt("relative_humidity_2m")+"%  ·  осадки "+current.getInt("precipitation_probability")+"%  ·  " +
                Math.round(current.getDouble("wind_speed_10m")/3.6)+" м/с|"+next+"|Восход "+HM.format(rise)+"  ·  закат "+HM.format(set);
            s.weatherValid=true;
        }catch(Exception ignored){s.stale=false;}
    }
    void city(String value){
        generation++;busy=false;lastTry=0;
        s.city=value;s.weatherEnabled=true;
        prefs.edit().putString("city",value).putBoolean("weather",true).remove("stamp").remove("forecast").remove("coords").remove("next").remove("fail").apply();
        read();refresh(true);
    }
    void toggle(){
        generation++;busy=false;s.weatherEnabled=!s.weatherEnabled;
        prefs.edit().putBoolean("weather",s.weatherEnabled).apply();read();refresh(false);
    }
    void refresh(boolean force){
        long now=System.currentTimeMillis(),next=prefs.getLong("next",0);
        if(!s.weatherEnabled||busy||(!force&&now<next&&next-now<14400000)||Math.abs(now-lastTry)<15000)return;
        if(s.netKnown&&!s.online&&s.networkIcon.equals("offline"))return;
        busy=true;lastTry=now;
        String city=s.city;
        if(!s.weatherValid)s.weatherNote="Запрашиваем прогноз…";
        int epoch=generation;
        worker.execute(()->{
            String coords=prefs.getString("coords","");
            String result="";
            try{
                if(coords.isEmpty()){
                    {
                        JSONObject location=query("https://geocoding-api.open-meteo.com/v1/search?count=1&language=ru&name="+
                            URLEncoder.encode(city,"UTF-8")).getJSONArray("results").getJSONObject(0);
                        coords="latitude="+location.getDouble("latitude")+"&longitude="+location.getDouble("longitude");
                    }
                }
                if(epoch!=generation)return;
                JSONObject data=query("https://api.open-meteo.com/v1/forecast?"+coords+
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,precipitation_probability"+
                    "&hourly=temperature_2m&daily=sunrise,sunset&forecast_days=2&timezone=auto&timeformat=unixtime");
                JSONObject current=data.getJSONObject("current");
                for(String field:new String[]{"temperature_2m","apparent_temperature","relative_humidity_2m","weather_code","wind_speed_10m","precipitation_probability"})
                    current.getDouble(field);
                data.getJSONObject("daily").getJSONArray("sunrise").getLong(0);
                result=data.toString();
            }catch(Exception ignored){ }
            String json=result,location=coords;
            main.post(()->{
                if(epoch!=generation)return;
                busy=false;
                long stamp=System.currentTimeMillis();
                if(!json.isEmpty())prefs.edit().putString("coords",location).putString("forecast",json).putLong("stamp",stamp)
                    .putLong("next",stamp+3600000).putInt("fail",0).apply();
                else{
                    int failures=Math.min(4,prefs.getInt("fail",0)+1);
                    prefs.edit().putInt("fail",failures).putLong("next",stamp+(300000L<<failures)).apply();
                }
                read();changed.run();
            });
        });
    }
    void close(){generation++;worker.shutdownNow();}
}
