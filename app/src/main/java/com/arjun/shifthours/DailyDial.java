package com.arjun.shifthours;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Locale;

/** Daily total and its goal share a single visual scale. */
final class DailyDial extends View {
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF bounds=new RectF();
    final Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    final Typeface regular=Typeface.create("sans-serif",Typeface.NORMAL);
    long total=-1,goal=ShiftMath.DAY_GOAL;
    boolean active;
    DailyDial(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
    void update(long daily,boolean working,long newGoal){
        if(total/1000==daily/1000&&total>=0&&active==working&&goal==newGoal)return;
        if(total<0||daily/60000!=total/60000||active!=working||goal!=newGoal)
            setContentDescription((working?"On shift. ":"Off shift. ")+ShiftMath.duration(daily)+" worked today. Goal "+ShiftMath.goalLabel(newGoal)+". Tap to edit shift length.");
        total=daily;goal=newGoal;active=working;invalidate();
    }
    void word(Canvas c,String str,float y,float sz,int ink,boolean bold,float limit){
        paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(bold?medium:regular);
        paint.setTextSize(sz*Math.min(1.15f,getResources().getConfiguration().fontScale));paint.setColor(ink);
        if(paint.measureText(str)>limit)paint.setTextSize(paint.getTextSize()*limit/paint.measureText(str));
        c.drawText(str,0,y,paint);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float scale=Math.min(getWidth(),getHeight())/244f;
        c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(scale,scale);
        float pct=Math.min(1,Math.max(0,total/(float)goal));
        paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff24313E);paint.setStrokeWidth(10);
        paint.setStrokeCap(Paint.Cap.ROUND);bounds.set(-113,-113,113,113);c.drawCircle(0,0,113,paint);
        paint.setColor(Screen.MINT);if(pct>0)c.drawArc(bounds,-90,360*pct,false,paint);
        c.save();
        for(int j=0;j<72;j++){
            boolean major=j%8==0;
            paint.setColor(j<72*pct?0xff70B8A4:major?0xff768697:0xff394957);
            paint.setStrokeWidth(major?1.65f:1.1f);c.drawLine(0,-99,0,major?-91:-96,paint);c.rotate(5);
        }
        c.restore();
        paint.setStyle(Paint.Style.FILL);paint.setColor(Screen.MINT);c.save();c.rotate(pct*360);c.drawCircle(0,-113,6,paint);
        paint.setColor(Screen.BG);c.drawCircle(0,-113,2.3f,paint);c.restore();
        long s=Math.max(0,total)/1000;
        word(c,active?"On shift":total>0?"Off shift":"Ready to start",-35,13,active?Screen.MINT:Screen.MUTED,true,135);
        paint.setFontFeatureSettings("tnum");paint.setLetterSpacing(-.035f);
        word(c,String.format(Locale.US,"%02d:%02d:%02d",s/3600,s/60%60,s%60),13,40,Screen.TEXT,true,168);
        paint.setLetterSpacing(0);
        word(c,pct>=1?"Daily goal met":"of "+ShiftMath.goalLabel(goal)+" today",44,14,pct>=1?Screen.MINT:Screen.MUTED,false,140);
        c.restore();
    }
}
