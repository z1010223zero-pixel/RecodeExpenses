package com.example.recordexpenses;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.fragment.app.Fragment;

public class ChartsFragment extends Fragment {

    private ChartsScreenController controller;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.activity_chart, container, false);
        controller = new ChartsScreenController(requireActivity(), view);
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (controller != null) {
            controller.refresh();
        }
    }
}
