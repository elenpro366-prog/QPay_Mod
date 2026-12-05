
package com.qpay.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.qpay.client.ClientKarwaData.KarwaOrderView;
import com.qpay.karwa.KarwaSavedData.OrderStatus;
import com.qpay.network.KarwaActionPacket;
import com.qpay.network.QPayNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import java.util.List;

public final class KarwaPhoneApp {
    private static String destination = "";
    private static String plate = "";
    private static String notice = "";
    private static boolean destinationFocus;
    private static boolean plateFocus;
    private static int syncTicks;

    private KarwaPhoneApp() {}

    public static void onOpen() {
        notice = "";
        destinationFocus = false;
        plateFocus = false;
        QPayNetwork.sendKarwaAction(KarwaActionPacket.requestSync());
    }

    public static void onClose() {
        destinationFocus = false;
        plateFocus = false;
    }

    public static void tick() {
        if (++syncTicks >= 40) {
            syncTicks = 0;
            QPayNetwork.sendKarwaAction(KarwaActionPacket.requestSync());
        }
    }

    public static void render(PoseStack pose, Font font, int sx, int sy, int sw, int sh, boolean driver) {
        int x = sx + 8;
        int w = sw - 16;
        int y = sy + 91;
        if (driver) renderDriver(pose, font, x, y, w);
        else renderPassenger(pose, font, x, y, w);
        if (!notice.isEmpty()) {
            int by = sy + sh - 25;
            GuiComponent.fill(pose, x, by - 13, x + w, by + 2, 0xDD202020);
            font.draw(pose, fit(font, notice, w - 8), x + 4, by - 10, 0xFFFFD36A);
        }
    }

    private static void renderPassenger(PoseStack p, Font f, int x, int y, int w) {
        KarwaOrderView o = passengerOrder();
        if (o != null) {
            line(p,f,x,y,"Заказ #" + o.id,0xFFFFFFFF);
            line(p,f,x,y+16,"Статус: " + status(o.status),0xFFFFD36A);
            line(p,f,x,y+32,"Стоимость: " + o.fare + " ₽",0xFFFFFFFF);
            line(p,f,x,y+48,"Водитель: " + dash(o.driverName),0xFFDDDDDD);
            line(p,f,x,y+64,"Авто: " + dash(o.driverPlate),0xFFDDDDDD);
            line(p,f,x,y+80,"Назначение: " + Math.round(o.destinationX) + ", " + Math.round(o.destinationZ),0xFFBBBBBB);
            if (o.hasDriverPosition) line(p,f,x,y+96,"Водитель: " + Math.round(o.driverX) + ", " + Math.round(o.driverZ),0xFF80D8FF);
            if (cancellable(o.status)) button(p,f,x,y+119,w,18,"ОТМЕНИТЬ ЗАКАЗ",0xFF963C3C);
            else if ("COMPLETED".equals(o.status)) line(p,f,x,y+120,"Поездка завершена",0xFF7DE0A0);
            return;
        }
        line(p,f,x,y,"Куда едем?",0xFFFFFFFF);
        line(p,f,x,y+17,"Координаты X и Z:",0xFFCCCCCC);
        input(p,f,x,y+30,w,destination,destinationFocus);
        long fare = estimate();
        if (fare >= 0) {
            line(p,f,x,y+56,"Предварительно: " + fare + " ₽",0xFF7DE0A0);
            line(p,f,x,y+72,"Тариф: 8 ₽ + 1 ₽ / 30 блоков",0xFFAAAAAA);
        } else {
            line(p,f,x,y+56,"Введите X Z через пробел",0xFFAAAAAA);
            line(p,f,x,y+72,"Маршрут рассчитывается по QMaps",0xFFAAAAAA);
        }
        button(p,f,x,y+98,w,18,"ЗАКАЗАТЬ ПОЕЗДКУ",0xFF287B55);
        line(p,f,x,y+123,"Например: 120 -45",0xFF999999);
    }

    private static void renderDriver(PoseStack p, Font f, int x, int y, int w) {
        line(p,f,x,y,"Номер автомобиля:",0xFFFFFFFF);
        input(p,f,x,y+14,w-49,plate,plateFocus);
        button(p,f,x+w-45,y+14,45,16,"OK",0xFF356E9B);
        KarwaOrderView active = driverOrder();
        if (active != null) {
            int cy=y+39;
            line(p,f,x,cy,"Активный заказ #" + active.id,0xFFFFFFFF);
            line(p,f,x,cy+16,"Пассажир: " + active.passengerName,0xFFDDDDDD);
            line(p,f,x,cy+32,"Стоимость: " + active.fare + " ₽",0xFF7DE0A0);
            line(p,f,x,cy+48,"Статус: " + status(active.status),0xFFFFD36A);
            line(p,f,x,cy+64,"Забрать: " + Math.round(active.pickupX) + ", " + Math.round(active.pickupZ),0xFFCCCCCC);
            line(p,f,x,cy+80,"Куда: " + Math.round(active.destinationX) + ", " + Math.round(active.destinationZ),0xFFCCCCCC);
            String next=nextButton(active.status);
            if(next!=null) button(p,f,x,cy+101,w,18,next,0xFF287B55);
            if(cancellable(active.status)) button(p,f,x,cy+124,w,18,"ОТМЕНИТЬ ЗАКАЗ",0xFF963C3C);
            return;
        }
        line(p,f,x,y+39,"Доступные заказы:",0xFFFFFFFF);
        int cy=y+56, shown=0;
        for(KarwaOrderView o:ClientKarwaData.getOrders()) {
            if(!"WAITING".equals(o.status)||o.passengerName.equals(playerName())) continue;
            if(shown++>=2) break;
            line(p,f,x,cy,"#" + o.id + " • " + o.passengerName,0xFFFFFFFF);
            line(p,f,x,cy+13,Math.round(o.distance)+" блоков • "+o.fare+" ₽",0xFF7DE0A0);
            line(p,f,x,cy+26,"От: "+Math.round(o.pickupX)+", "+Math.round(o.pickupZ),0xFFBBBBBB);
            button(p,f,x,cy+39,w/2-2,16,"ПРИНЯТЬ",0xFF287B55);
            button(p,f,x+w/2+2,cy+39,w/2-2,16,"СКРЫТЬ",0xFF555B65);
            cy+=65;
        }
        if(shown==0) line(p,f,x,cy,"Пока нет доступных заказов",0xFFBBBBBB);
    }

    public static boolean click(double mx,double my,int sx,int sy,int sw,boolean driver) {
        int x=sx+8,w=sw-16,y=sy+91;
        if(!driver) {
            KarwaOrderView o=passengerOrder();
            if(o!=null) {
                if(cancellable(o.status)&&inside(mx,my,x,y+119,w,18)) {
                    QPayNetwork.sendKarwaAction(KarwaActionPacket.cancelOrder(o.id));
                    notice="Отмена отправлена";
                }
                return true;
            }
            destinationFocus=inside(mx,my,x,y+30,w,18); plateFocus=false;
            if(inside(mx,my,x,y+98,w,18)) {
                double[] d=parse();
                Minecraft mc=Minecraft.getInstance();
                if(d==null) notice="Введите X и Z через пробел";
                else if(mc.player==null||mc.level==null||mc.level.dimension()!=net.minecraft.world.level.Level.OVERWORLD)
                    notice="Доступно только в Верхнем мире";
                else {
                    QPayNetwork.sendKarwaAction(KarwaActionPacket.createOrder(d[0],mc.player.getY(),d[1]));
                    notice="Заказ отправлен";
                }
                return true;
            }
            return true;
        }

        plateFocus=inside(mx,my,x,y+14,w-49,18); destinationFocus=false;
        if(inside(mx,my,x+w-45,y+14,45,16)) {
            if(plate.trim().length()<2) notice="Номер слишком короткий";
            else { QPayNetwork.sendKarwaAction(KarwaActionPacket.setPlate(plate.trim())); notice="Номер отправлен"; }
            plateFocus=false; return true;
        }
        KarwaOrderView o=driverOrder();
        if(o!=null) {
            int cy=y+39;
            if(inside(mx,my,x,cy+101,w,18)) {
                String s=nextValue(o.status);
                if(s!=null) { QPayNetwork.sendKarwaAction(KarwaActionPacket.updateStatus(o.id,OrderStatus.valueOf(s))); notice="Статус обновлён"; }
                return true;
            }
            if(cancellable(o.status)&&inside(mx,my,x,cy+124,w,18)) {
                QPayNetwork.sendKarwaAction(KarwaActionPacket.cancelOrder(o.id)); notice="Отмена отправлена"; return true;
            }
            return true;
        }
        int cy=y+56,shown=0;
        for(KarwaOrderView order:ClientKarwaData.getOrders()) {
            if(!"WAITING".equals(order.status)||order.passengerName.equals(playerName())) continue;
            if(shown++>=2) break;
            if(inside(mx,my,x,cy+39,w/2-2,16)) {
                QPayNetwork.sendKarwaAction(KarwaActionPacket.acceptOrder(order.id)); notice="Принятие отправлено"; return true;
            }
            if(inside(mx,my,x+w/2+2,cy+39,w/2-2,16)) {
                QPayNetwork.sendKarwaAction(KarwaActionPacket.declineOrder(order.id)); notice="Заказ скрыт"; return true;
            }
            cy+=65;
        }
        return true;
    }

    public static boolean charTyped(char c) {
        if(destinationFocus&&(Character.isDigit(c)||c=='-'||c==' '||c==',')) {
            if(destination.length()<24) destination+=c; return true;
        }
        if(plateFocus&&(Character.isLetterOrDigit(c)||c=='-'||c==' ')) {
            if(plate.length()<12) plate+=Character.toUpperCase(c); return true;
        }
        return false;
    }

    public static boolean keyPressed(int key) {
        if(key==256) { destinationFocus=false; plateFocus=false; return false; }
        if(key==259) {
            if(destinationFocus&&!destination.isEmpty()) { destination=destination.substring(0,destination.length()-1); return true; }
            if(plateFocus&&!plate.isEmpty()) { plate=plate.substring(0,plate.length()-1); return true; }
        }
        if(key==257||key==335) {
            if(destinationFocus) { destinationFocus=false; return true; }
            if(plateFocus) {
                if(plate.trim().length()>=2) { QPayNetwork.sendKarwaAction(KarwaActionPacket.setPlate(plate.trim())); notice="Номер отправлен"; }
                plateFocus=false; return true;
            }
        }
        return destinationFocus||plateFocus;
    }

    private static KarwaOrderView passengerOrder() {
        String n=playerName();
        for(KarwaOrderView o:ClientKarwaData.getOrders()) if(n.equals(o.passengerName)&&active(o.status)) return o;
        return null;
    }
    private static KarwaOrderView driverOrder() {
        String n=playerName();
        for(KarwaOrderView o:ClientKarwaData.getOrders()) if(n.equals(o.driverName)&&active(o.status)) return o;
        return null;
    }
    private static String playerName() {
        Minecraft m=Minecraft.getInstance(); return m.player==null?"":m.player.getGameProfile().getName();
    }
    private static boolean active(String s) { return "WAITING".equals(s)||"ACCEPTED".equals(s)||"PICKUP".equals(s)||"IN_RIDE".equals(s); }
    private static boolean cancellable(String s) { return "WAITING".equals(s)||"ACCEPTED".equals(s)||"PICKUP".equals(s); }
    private static String nextButton(String s) {
        if("ACCEPTED".equals(s)) return "ОТМЕТИТЬ ПРИБЫТИЕ";
        if("PICKUP".equals(s)) return "НАЧАТЬ ПОЕЗДКУ";
        if("IN_RIDE".equals(s)) return "ЗАВЕРШИТЬ ПОЕЗДКУ";
        return null;
    }
    private static String nextValue(String s) {
        if("ACCEPTED".equals(s)) return "PICKUP";
        if("PICKUP".equals(s)) return "IN_RIDE";
        if("IN_RIDE".equals(s)) return "COMPLETED";
        return null;
    }
    private static String status(String s) {
        if("WAITING".equals(s)) return "Ищем водителя";
        if("ACCEPTED".equals(s)) return "Водитель едет к вам";
        if("PICKUP".equals(s)) return "Водитель прибыл";
        if("IN_RIDE".equals(s)) return "В поездке";
        if("COMPLETED".equals(s)) return "Завершена";
        if("CANCELLED".equals(s)) return "Отменена";
        return s;
    }
    private static long estimate() {
        Minecraft m=Minecraft.getInstance(); double[] d=parse();
        if(d==null||m.player==null) return -1;
        QMapsRoutePlanner.Route r=QMapsRoutePlanner.findRoute(ClientQMapsData.getRoads(),ClientQMapsData.getIntersections(),
                m.player.getX(),m.player.getZ(),d[0],d[1]);
        if(r==null||!Double.isFinite(r.getDistance())) return -1;
        return 8L+Math.max(0L,(long)Math.ceil(r.getDistance()/30.0D));
    }
    private static double[] parse() {
        String[] a=destination.trim().split("[,\\s]+");
        if(a.length!=2) return null;
        try {
            double xx=Double.parseDouble(a[0]),zz=Double.parseDouble(a[1]);
            return Double.isFinite(xx)&&Double.isFinite(zz)?new double[]{xx,zz}:null;
        } catch(NumberFormatException e) { return null; }
    }
    private static void input(PoseStack p,Font f,int x,int y,int w,String value,boolean focus) {
        GuiComponent.fill(p,x,y,x+w,y+18,focus?0xFF414B58:0xFF292D34);
        GuiComponent.fill(p,x,y,x+w,y+1,focus?0xFF75B8EF:0xFF555B65);
        String s=value.isEmpty()?(focus?"|":"Нажмите для ввода"):value;
        f.draw(p,fit(f,s,w-8),x+4,y+5,value.isEmpty()?0xFF999999:0xFFFFFFFF);
    }
    private static void button(PoseStack p,Font f,int x,int y,int w,int h,String text,int color) {
        GuiComponent.fill(p,x,y,x+w,y+h,color);
        String s=fit(f,text,w-6); f.draw(p,s,x+Math.max(3,(w-f.width(s))/2),y+(h-8)/2,0xFFFFFFFF);
    }
    private static void line(PoseStack p,Font f,int x,int y,String s,int color) { f.draw(p,fit(f,s,164),x,y,color); }
    private static String fit(Font f,String s,int max) {
        if(f.width(s)<=max) return s;
        while(!s.isEmpty()&&f.width(s+"...")>max) s=s.substring(0,s.length()-1);
        return s+"...";
    }
    private static String dash(String s) { return s==null||s.isBlank()?"—":s; }
    private static boolean inside(double mx,double my,int x,int y,int w,int h) { return mx>=x&&mx<=x+w&&my>=y&&my<=y+h; }
}
