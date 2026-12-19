package com.gathin.tvhome;

import static com.gathin.tvhome.HorizonState.*;
import java.util.ArrayDeque;

final class HorizonMenus {
    final HorizonState s;
    final ArrayDeque<String> pages=new ArrayDeque<>();
    final ArrayDeque<Integer> positions=new ArrayDeque<>();
    HorizonMenus(HorizonState state){s=state;}
    void show(String page){
        if(!s.panel.isEmpty()){pages.push(s.panel);positions.push(s.menuIndex);}
        s.panel=page;s.menuIndex=0;build();
    }
    void clear(){pages.clear();positions.clear();s.panel="";s.menuIndex=0;s.menu.clear();}
    void back(){
        if(pages.isEmpty()){clear();return;}
        s.panel=pages.pop();s.menuIndex=positions.pop();build();
    }
    private Item row(String action,String icon,String title,String detail){
        Item i=new Item(action,title,detail,icon);s.menu.add(i);return i;
    }
    private void title(String title,String detail){s.heading=title;s.sub=detail;}
    private void options(String prefix,String[] names,int chosen,String icon){
        for(int i=0;i<names.length;i++)row(prefix+i,chosen==i?"check":icon,names[i],chosen==i?"Выбрано":"");
    }
    void build(){
        if(s.panel.isEmpty())return;
        s.menu.clear();
        switch(s.panel){
            case "control":
                title("Управление","Телевизор и подключённые устройства");
                row("vpn",s.vpnMark(),"VPN",s.vpnLabel());
                row("audio",s.sound(),"Звук",s.route+"  ·  "+s.volumeText());
                row("network",s.networkIcon,"Сеть",s.net);
                row("input","input","Источник",s.source);
                row("sleep","moon","Таймер сна",s.sleep);
                row("look","sliders","Оформление",s.wallName()+"  ·  "+QUALITY[s.quality]);
                row("bluetooth","bt","Bluetooth",s.blue);
                row("picture","tv","Изображение","Параметры телевизора");
                row("weather",s.weather,"Погода",s.city);
                row("diag","info","Диагностика",s.storage);
                row("storage","usb","Память",s.storage);
                if(s.usb)row("files","usb","Файлы","Подключён накопитель");
                row("settings","gear","Системные настройки","StarOS");
                row("classic","apps","Классический режим","Для возврата удерживайте Меню");
                break;
            case "vpn":
                title("VPN",s.vpnError.isEmpty()?s.vpnLabel():s.vpnError);
                row("toggle",s.vpnMark(),s.waiting||!s.vpnKnown?s.vpnLabel():s.vpn?"Отключить":"Подключить","Текущая локация AmneziaVPN");
                row("locations","vpn","Выбрать локацию","Открыть AmneziaVPN");
                row("vpnsettings","gear","Настройки VPN","Системное подключение");
                break;
            case "audio":
                title("Звук",s.route+"  ·  ТВ "+s.volumeText());
                Item v=row("louder","plus","Громче","Уровень ТВ  ·  "+s.volumeText());
                v.progress=s.max>0?s.volume/(float)s.max:-1;
                row("quieter","minus","Тише","");
                row("mute",s.sound(),s.muted?"Включить звук":"Без звука","");
                row("bluetooth","bt","Bluetooth",s.blue);
                row("soundsettings",s.outputMark(),"Выход звука",s.a2dp?"Уровень колонки может отличаться":"Системные настройки");
                break;
            case "network":
                title("Сеть",s.netKnown?s.online?"Доступ в интернет подтверждён":"Интернет не подтверждён":"Состояние неизвестно");
                row("wifi",s.networkIcon,s.net,s.signal>0?"Уровень сигнала  "+s.signal+" из 4":"Настройки сети");
                row("vpn",s.vpnMark(),"VPN",s.vpnLabel());
                row("bluetooth","bt","Bluetooth",s.blue);
                row("retry","info","Обновить состояние","");
                break;
            case "input":
                title("Источник","Входы, доступные в StarOS");
                s.menu.addAll(s.inputs);
                row("live","tv","Эфирное ТВ","Открыть приложение ТВ");
                row("settings","gear","Настройки телевизора","");
                break;
            case "sleep":
                title("Таймер сна","Заставка на главном экране");
                row("timer0","power","Отменить таймер",s.sleep);
                for(int i:new int[]{15,30,45,60,90})row("timer"+i,"moon",i+" мин","");
                row("settings","gear","Сон телевизора","Настройки StarOS");
                break;
            case "look":
                title("Оформление","Astralume  /  "+s.wallName());
                row("themes","ambient","Обои",s.wallName());
                row("period","sun","Время суток",PERIODS[s.period]);
                row("quality","sliders","Качество",QUALITY[s.quality]);
                row("glass",s.glassEnabled()?"check":"ambient","LumeGlass",s.glass?(s.quality==2?"Приостановлено в Lite":"Включено"):"Выключено");
                row("savers","moon","Заставка",s.idleName());
                row("gallery","ambient","Мои изображения","С телевизора, USB или компьютера");
                row("motion","play","Анимации",s.motion==0?"Выключены":s.motion==1?"Обычные":"Сокращённые");
                row("format","clock","Формат времени",s.clock==0?"Как в системе":s.clock==1?"24 часа":"12 часов");
                row("cinema","film","Кино",s.cinema?"Включён":"Выключен");
                row("ambient","ambient","Интерьер","Часы и погода");
                break;
            case "gallery":
                title("Мои изображения",s.photos.size()+" из "+GalleryRules.LIMIT+"   ·   JPG, PNG, WebP до 20 МБ");
                row("pickPhoto","ambient",s.importing?"Загрузка…":"Добавить с ТВ или USB","Выбрать файл на телевизоре");
                row("fromPC","usb","Передать с компьютера","Windows  ·  Upload.cmd");
                for(int i=0;i<s.photos.size();i++){
                    String id=s.photos.get(i);
                    boolean wall=id.equals(s.userWall),idle=id.equals(s.userIdle);
                    row("photo:"+id,"pic:"+id,"Фото "+(i+1),wall&&idle?"Обои и заставка":wall?"Главный экран":idle?"Заставка":"ОК для выбора");
                }
                break;
            case "fromPC":
                title("Загрузка с ПК","ТВ и ПК должны быть в одной сети");
                row("back","usb","1. Откройте Upload.cmd","Из архива Astralume для Windows");
                row("back","wifi4","2. Укажите адрес ТВ","Разрешите подключение на ТВ");
                row("back","ambient","3. Выберите файл на ПК","Фото появится в галерее");
                row("back","back","Вернуться в галерею","После передачи отключите отладку");
                break;
            case "photo":
                title("Фото "+(s.photos.indexOf(s.photo)+1),"Применить изображение");
                row("samplePhoto","pic:"+s.photo,"Посмотреть","На весь экран с часами");
                row("photoWall","ambient","На главный экран","С подсветкой приложений");
                row("photoIdle","moon","На заставку","В режиме «Интерьер»");
                row("photoBoth","check","На оба экрана","");
                row("removePhoto","minus","Удалить из галереи","Оригинал останется на носителе");
                break;
            case "removePhoto":
                title("Удалить фото?","Встроенные обои останутся доступны");
                row("back","back","Отмена","");
                row("deletePhoto","minus","Удалить копию с ТВ","Оригинал сохранится");
                break;
            case "savers":
                title("Заставка","Astralume  /  Интерьер");
                for(int i=0;i<SAVERS.length;i++)row("preview"+i,"mini"+i,SAVERS[i],s.userIdle.isEmpty()&&s.saver==i?"Выбрано":"ОК для просмотра");
                break;
            case "themes":
                title("Обои","Выберите оформление");
                for(int j=0;j<THEMES.length;j++){
                    int i=j==0?ASTRA:j-1;
                    row("theme:"+i,!s.customHome()&&i==s.theme?"check":i==ASTRA?"lume_star":"ambient",
                        THEMES[i],!s.customHome()&&i==s.theme?"Выбрано":i==ASTRA?"Световой горизонт":"");
                }
                break;
            case "period":title("Время суток","Меняется только освещение фона");options("period:",PERIODS,s.period,"sun");break;
            case "quality":
                title("Качество","Визуальные эффекты");
                row("quality:0",s.quality==0?"check":"ambient","Full","Дополнительное освещение и переходы");
                row("quality:1",s.quality==1?"check":"ambient","Balanced","Основные эффекты");
                row("quality:2",s.quality==2?"check":"ambient","Lite","Мягкий свет без анимации фона");break;
            case "weather":
                title(s.city.isEmpty()?"Погода":s.city+(s.weatherValid?"   "+s.temp:""),s.weatherNote+"  ·  Open-Meteo");
                if(s.weatherValid){
                    String[] a=s.forecast.split("\\|");
                    row("refresh",s.weather,a[0],a[1]);
                    row("refresh","clock","Ближайшие часы",a[2]);
                    row("refresh","sun","Световой день",a[3]);
                }
                row("city","ambient","Выбрать город",s.city);
                if(s.weatherEnabled)row("refresh","cloud","Обновить прогноз","");
                row("weatherToggle","power",s.weatherEnabled?"Отключить погоду":"Включить погоду","");
                break;
            case "diag":
                title("Диагностика","Astralume 8.2  ·  "+QUALITY[s.quality]);
                row("network",s.networkIcon,s.net,s.online?"Интернет подтверждён":"Интернет не подтверждён");
                row("vpn",s.vpnMark(),"VPN",s.vpnLabel());
                row("audio",s.sound(),s.route,"Громкость ТВ  ·  "+s.volumeText());
                row("storage","usb","Хранилище",s.storage);
                row("weather","cloud","Погода",s.weatherNote);
                row("input","input","Входы ТВ","Доступно  ·  "+s.inputs.size());
                row("retry","info","Обновить состояние","");
                break;
            case "context":
                title(s.contextTitle,"Действия с приложением");
                row("open","play","Открыть","");
                row("slot","apps","В избранное","Выбрать позицию");
                for(Item a:s.dock)if(a.key.equals(s.contextKey))row("remove","minus","Убрать из избранного","Останется в каталоге");
                row("details","info","О приложении","Настройки Android");
                break;
            case "slot":
                title("Избранное","Выберите позицию");
                for(int i=0;i<5;i++){
                    Item a=i<s.dock.size()-1?s.dock.get(i):null;
                    row("slot:"+i,a!=null&&a.key.equals(s.contextKey)?"check":"apps","Позиция "+(i+1),a==null?"Свободно":a.name);
                    if(a==null)break;
                }
                break;
            default:row("back","back","Назад","");break;
        }
        s.menuIndex=clamp(s.menuIndex,s.menu.size());
    }
}
