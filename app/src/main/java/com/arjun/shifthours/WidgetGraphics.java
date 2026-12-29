package com.arjun.shifthours;

import android.graphics.*;

/** Small transparent graphics for the two non-linear widget scales. */
final class WidgetGraphics {
    private WidgetGraphics(){}
    static Bitmap rings(int day,int week){
        Bitmap bitmap=Bitmap.createBitmap(240,240,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        canvas.translate(120,120);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeWidth(18);
        ring(canvas,pen,106,day,0xffD9D2EE,0xff8063D7);
        ring(canvas,pen,78,week,0xffC3E1DD,0xff349B91);
        pen.setStyle(Paint.Style.FILL);
        pen.setTextAlign(Paint.Align.CENTER);
        pen.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        pen.setColor(0xff25233A);
        pen.setTextSize(42);
        canvas.drawText(day/10+"%",0,5,pen);
        pen.setTextSize(23);
        canvas.drawText("Today",0,34,pen);
        return bitmap;
    }
    private static void ring(Canvas canvas,Paint pen,float r,int progress,int track,int ink){
        pen.setColor(track);
        canvas.drawCircle(0,0,r,pen);
        pen.setColor(ink);
        if(progress>0)canvas.drawArc(-r,-r,r,r,-90,progress*.36f,false,pen);
    }
    static Bitmap ticks(int day){
        Bitmap bitmap=Bitmap.createBitmap(584,28,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        pen.setStrokeWidth(6);
        pen.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<37;i++){
            pen.setColor(i<37*day/1000?0xffC96C35:0xffD9C9B3);
            canvas.drawLine(4+16*i, i%4==0?3:9,4+16*i,25,pen);
        }
        return bitmap;
    }
}
