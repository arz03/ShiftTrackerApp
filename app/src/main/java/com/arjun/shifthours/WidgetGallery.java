package com.arjun.shifthours;

import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.view.View;
import android.widget.*;
import java.time.*;

final class WidgetGallery {
    private WidgetGallery(){}
    static void show(MainActivity a){
        LinearLayout list=a.col();
        list.setPadding(a.dp(12),a.dp(6),a.dp(12),a.dp(8));
        ScrollView scroll=new ScrollView(a);
        scroll.addView(list);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Choose a widget")
            .setView(scroll).setNegativeButton("Close",null).create();
        a.add(list,a.label("Sample shifts shown. All widgets share your hours and shift length.",14,Screen.MUTED,false),0);
        long start=LocalDate.now().atTime(9,59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long goal=new ShiftStore(a).goal();
        long elapsed=goal*407/540; // Match the example shift at about 75% of its goal.
        ShiftStore.Snapshot sample=new ShiftStore.Snapshot(start,start,elapsed,elapsed+546*60000L,goal);
        for(ShiftWidget.Style style:ShiftWidget.Style.values()){
            LinearLayout header=a.row();
            boolean compact=style==ShiftWidget.Style.COMPACT;
            a.flex(header,a.label(style.title+(compact?"   4 × 1":"   4 × 2"),16,Screen.TEXT,true),1,0);
            Button add=a.link("Add",()->pin(a,dialog,style));
            add.setContentDescription("Add "+style.title+" widget");
            header.addView(add);
            a.add(list,header,6);
            int height=compact?82:188;
            View preview=ShiftWidget.views(a,style,sample,start+elapsed,height,true).apply(a,list);
            preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            list.addView(preview,new LinearLayout.LayoutParams(-1,a.dp(height)));
        }
        dialog.show();
        a.styleDialog(dialog);
    }
    private static void pin(MainActivity a,AlertDialog dialog,ShiftWidget.Style style){
        AppWidgetManager manager=AppWidgetManager.getInstance(a);
        if(manager.isRequestPinAppWidgetSupported()&&manager.requestPinAppWidget(style.component(a),null,null)){
            dialog.dismiss();
            return;
        }
        AlertDialog help=new AlertDialog.Builder(a).setTitle("Add "+style.title)
            .setMessage("Long-press an empty area of your home screen. Choose Widgets → Shift Hours and drag "+style.title+" into place.")
            .setPositiveButton("OK",null).show();
        a.styleDialog(help);
    }
}
