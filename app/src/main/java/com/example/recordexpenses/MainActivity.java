package com.example.recordexpenses;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;

public class MainActivity extends AppCompatActivity {

    private DetailsScreenController controller;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        controller = new DetailsScreenController(this, findViewById(android.R.id.content));
    }

    @Override
    protected void onResume() {
        super.onResume();
        controller.refresh();
    }
}
