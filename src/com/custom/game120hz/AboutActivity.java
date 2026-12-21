package com.custom.game120hz;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Kept for old shortcuts/intents: About now lives in the home screen's About tab. */
public class AboutActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startActivity(new Intent(this, HomeActivity.class).putExtra(HomeActivity.EXTRA_TAB, HomeActivity.TAB_ABOUT)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
