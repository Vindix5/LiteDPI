package lite.dpi;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.widget.Button;

public class Main extends Activity {
    private Button button;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        button = new Button(this);
        button.setTextSize(28);
        button.setOnClickListener(v -> {
            if (Vpn.running) {
                startService(new Intent(this, Vpn.class).setAction("stop"));
                Vpn.running = false;
                update();
            } else {
                Intent ask = VpnService.prepare(this);
                if (ask != null) startActivityForResult(ask, 1); else start();
            }
        });
        setContentView(button);
        update();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result == RESULT_OK) start();
    }

    private void start() {
        Vpn.running = true;
        startService(new Intent(this, Vpn.class));
        update();
    }

    private void update() {
        button.setText(Vpn.running ? "Выключить" : "Включить");
    }
}
