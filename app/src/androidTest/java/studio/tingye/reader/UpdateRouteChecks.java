package studio.tingye.reader;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import java.util.ArrayList;

/** Exercise the installed application's controls while keeping the test independent of a browser. */
final class UpdateRouteChecks {
    static String run(Instrumentation test) throws Exception {
        DeskChecks ui = new DeskChecks(test);
        ui.a = (WordActivity)test.startActivitySync(new Intent(test.getTargetContext(), WordActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for (int i = 0; i < 250 && ui.a.data == null; ++i) Thread.sleep(80);
        ui.check(ui.a.data != null, "database ready");
        ArrayList<Intent> requests = new ArrayList<>();
        Instrumentation.ActivityMonitor web = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_VIEW.equals(intent.getAction())) return null;
                requests.add(new Intent(intent));
                return new Instrumentation.ActivityResult(Activity.RESULT_OK, null);
            }
        };
        test.addMonitor(web);
        try {
            ui.main(() -> ui.a.show("settings"));
            ui.main(() -> ui.click("下载与更新"));
            ui.main(() -> ui.click("前往官网下载"));
            ui.main(() -> ui.click("查看更新说明"));
            ui.check(requests.size() == 2, "two ACTION_VIEW requests, saw "+requests.size());
            String base = "https://chenlaoshiyf.github.io/Slovo/guide.html#";
            String[] targets = {"install", "release-notes"};
            StringBuilder result = new StringBuilder();
            for(int i=0; i<targets.length; i++) {
                String link = requests.get(i).getDataString();
                ui.check((base + targets[i]).equals(link), "unexpected route "+link);
                result.append("ACTION_VIEW ").append(link).append("\n");
            }
            return result.toString();
        } finally {
            test.removeMonitor(web);
            ui.main(() -> ui.a.finish());
        }
    }
}
