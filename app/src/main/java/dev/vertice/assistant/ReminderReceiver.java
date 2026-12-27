package dev.vertice.assistant;
import android.app.*;
import android.content.*;
import android.os.Build;

public final class ReminderReceiver extends BroadcastReceiver {
    static final String CHANNEL="vertice_reminders";
    static void channel(Context c){
        NotificationChannel ch=new NotificationChannel(CHANNEL,"Recordatorios de VÉRTICE",NotificationManager.IMPORTANCE_DEFAULT);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    private static PendingIntent alarmIntent(Context c,long id){
        Intent i=new Intent(c,ReminderReceiver.class).setData(android.net.Uri.parse("vertice://reminder/"+id)).putExtra("id",id);
        return PendingIntent.getBroadcast(c,(int)(id&0x7fffffff),i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static void schedule(Context c,long id,long due){
        channel(c);
        AlarmManager manager=c.getSystemService(AlarmManager.class);
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.max(due,System.currentTimeMillis()+1000),alarmIntent(c,id));
    }
    static void cancel(Context c,long id){c.getSystemService(AlarmManager.class).cancel(alarmIntent(c,id));}
    @Override public void onReceive(Context c,Intent i){
        long id=i.getLongExtra("id",-1);if(id<=0)return;
        MemoryVault memory=MemoryVault.get(c);MemoryVault.Entry row=memory.pending(id);
        if(row==null)return;
        if(row.due()>System.currentTimeMillis()){schedule(c,id,row.due());return;}
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(!manager.areNotificationsEnabled())return; // retained pending for next app launch
        channel(c);
        if(manager.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)return;
        PendingIntent launch=PendingIntent.getActivity(c,0,new Intent(c,ConsoleActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("VÉRTICE · Recordatorio").setContentText(row.text()).setStyle(new Notification.BigTextStyle().bigText(row.text()))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(launch).setAutoCancel(true).build();
        try{manager.notify((int)(10000+id%100000000),n);memory.fired(id);}catch(SecurityException ignored){}
    }
}
