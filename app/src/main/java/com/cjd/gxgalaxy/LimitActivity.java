package com.cjd.gxgalaxy;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The launch blocker for the user's OWN daily playtime limit:
 * shown when a game they limited has used up today's minutes.
 * It carries their own message, set in the game's profile. It
 * is a speed bump, not a lock — the user can always open Gx
 * Galaxy and change the limit — and it says so.
 */
public class LimitActivity extends Activity {

    public static final String EXTRA_PKG = "pkg";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String pkg = getIntent().getStringExtra(EXTRA_PKG);
        if (pkg == null) pkg = "";
        float d = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xFF05060F);
        root.setPadding((int) (28 * d), (int) (28 * d),
                (int) (28 * d), (int) (28 * d));

        TextView title = new TextView(this);
        title.setText("Time is up for " + GameData.labelOf(this, pkg));
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView msg = new TextView(this);
        msg.setText(GxStore.of(this).limitMessage());
        msg.setTextColor(0xFF9BA3B8);
        msg.setTextSize(15);
        msg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = (int) (14 * d);
        root.addView(msg, mlp);

        Button home = new Button(this);
        home.setText("Back to home screen");
        home.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            finish();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = (int) (26 * d);
        root.addView(home, blp);

        TextView note = new TextView(this);
        note.setText("You set this limit yourself. To change it, open Gx Galaxy → Games → this game → Daily limit.");
        note.setTextColor(0xFF9BA3B8);
        note.setTextSize(12);
        note.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = (int) (16 * d);
        root.addView(note, nlp);

        setContentView(root);
    }
}
