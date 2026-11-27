package ro.apptal.ai;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONArray;

import java.util.List;

/** Verifică mailurile noi o dată la ~15 minute, chiar dacă aplicația e închisă. */
public class MailWorker extends Worker {

    public MailWorker(@NonNull Context c, @NonNull WorkerParameters p) {
        super(c, p);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        SharedPreferences st = c.getSharedPreferences(Posta.STARE, Context.MODE_PRIVATE);
        if (!st.getBoolean("activ", false)) return Result.success();
        try {
            JSONArray conturi = new JSONArray(st.getString("conturi", "[]"));
            String clientId = st.getString("clientId", "");
            for (int i = 0; i < conturi.length(); i++) {
                try {
                    List<String[]> noi = Posta.noi(c, conturi.getJSONObject(i), clientId);
                    for (int j = 0; j < noi.size() && j < 3; j++) anunta(c, noi.get(j)[0], noi.get(j)[1]);
                } catch (Exception ignorat) {
                    // fără internet sau cont cu probleme: încercăm data viitoare
                }
            }
        } catch (Exception ignorat) {
            // configurare stricată
        }
        return Result.success();
    }

    static void anunta(Context c, String nume, String subiect) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("mailuri") == null) {
            nm.createNotificationChannel(new NotificationChannel("mailuri", "Mailuri noi",
                    NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent deschide = new Intent(c, MainActivity.class);
        deschide.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, deschide,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, "mailuri")
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle("✉️ Mail nou de la " + nume)
                .setContentText(subiect)
                .setAutoCancel(true)
                .setContentIntent(pi);
        try {
            NotificationManagerCompat.from(c).notify((int) (System.currentTimeMillis() % 100000) + 7000, b.build());
        } catch (SecurityException ignorat) {
            // utilizatorul nu a permis notificările
        }
    }
}
