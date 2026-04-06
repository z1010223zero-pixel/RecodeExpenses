package com.example.recordexpenses;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
public class ChartActivity extends AppCompatActivity {

    private ChartsScreenController controller;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chart);
        controller = new ChartsScreenController(this, findViewById(android.R.id.content));
    }

    @Override
    protected void onResume() {
        super.onResume();
        controller.refresh();
    }
}
