package com.arjun.shifthours;

import android.app.AlertDialog;
import android.app.Application;
import android.view.View;
import android.widget.*;
import java.time.*;
import java.util.HashSet;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static com.arjun.shifthours.ShiftMath.HOUR;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w320dp-h675dp-xhdpi")
public class WidgetTest {
    Application app;
    ShiftStore shifts;
    long start;
    @Before public void setup(){
        app=RuntimeEnvironment.getApplication();
        app.getSharedPreferences("shifts",0).edit().clear().commit();
        shifts=new ShiftStore(app);
        start=LocalDate.of(2026,12,29).atTime(21,15).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    @Test public void changingGoalPreservesHistoryAndActiveShift(){
        assertEquals(9*HOUR,shifts.goal());
        shifts.start(start-3*HOUR);
        shifts.stop(start-HOUR);
        shifts.start(start);
        long now=start+HOUR;
        ShiftStore.Snapshot before=shifts.snapshot(now);
        assertTrue(shifts.setGoal(8,30));
        ShiftStore.Snapshot after=new ShiftStore(app).snapshot(now);
        assertEquals(start,after.active);
        assertEquals(start+510*60000L,after.target());
        assertEquals(before.daily,after.daily);
        assertEquals(before.weekly,after.weekly);
        assertEquals(45*HOUR,ShiftMath.WEEK_GOAL);
        assertEquals("8h 30m",ShiftMath.goalLabel(after.goal));
        assertEquals(1,shifts.history().size());
    }

    @Test public void durationBoundsAreCheckedBeforeWriting(){
        assertTrue(shifts.setGoal(0,1));
        assertEquals("1m",ShiftMath.goalLabel(shifts.goal()));
        assertTrue(shifts.setGoal(24,0));
        assertFalse(shifts.setGoal(24,1));
        assertFalse(shifts.setGoal(0,0));
        assertFalse(shifts.setGoal(-1,30));
        assertFalse(shifts.setGoal(9,60));
        assertEquals(24*HOUR,shifts.goal());
    }

    private String label(View v,int id){return ((TextView)v.findViewById(id)).getText().toString();}
    @Test public void everyLayoutRendersBothStatesAndOvernightTargets() throws Exception {
        assertTrue(shifts.setGoal(8,30));
        shifts.start(start);
        long now=start+HOUR;
        ShiftStore.Snapshot on=shifts.snapshot(now);
        shifts.stop(now);
        ShiftStore.Snapshot off=shifts.snapshot(now);
        HashSet<Object> providers=new HashSet<>();
        for(ShiftWidget.Style style:ShiftWidget.Style.values()){
            providers.add(style.component(app));
            app.getPackageManager().getReceiverInfo(style.component(app),0);
            boolean classic=style==ShiftWidget.Style.CLASSIC,compact=style==ShiftWidget.Style.COMPACT;
            for(ShiftStore.Snapshot state:new ShiftStore.Snapshot[]{on,off}){
                boolean active=state.active>0;
                View v=ShiftWidget.views(app,style,state,now,170,false).apply(app,new FrameLayout(app));
                int height=compact?144:340;
                v.measure(View.MeasureSpec.makeMeasureSpec(580,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
                v.layout(0,0,580,height);
                assertTrue(label(v,R.id.daily_label).contains("8h 30m"));
                assertTrue(label(v,R.id.weekly_label).contains("45h"));
                assertTrue(label(v,style==ShiftWidget.Style.RINGS?R.id.range:R.id.target_time).endsWith("+1"));
                if(!compact)assertTrue(label(v,R.id.status).equalsIgnoreCase(active?"On shift":"Off shift"));
                int button=classic&&active?R.id.action_stop:R.id.action;
                assertTrue(label(v,button).equalsIgnoreCase(active?"Tap out":"Tap in"));
                assertEquals(View.VISIBLE,v.findViewById(button).getVisibility());
                assertTrue(v.findViewById(button).getHeight()>0);
            }
        }
        assertEquals(5,providers.size());
    }

    @Test public void galleryAndEditorOpenAndSave(){
        MainActivity screen=Robolectric.buildActivity(MainActivity.class).setup().get();
        WidgetGallery.show(screen);
        assertTrue(ShadowDialog.getLatestDialog().isShowing());
        ShadowDialog.getLatestDialog().dismiss();
        assertEquals(0,shifts.active());
        screen.goalButton.performClick();
        AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();
        View body=dialog.getWindow().getDecorView();
        ((EditText)body.findViewWithTag("hours")).setText("08");
        ((EditText)body.findViewWithTag("minutes")).setText("30");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        assertEquals(510*60000L,shifts.goal());
        assertEquals("8h 30m",screen.goalButton.getText().toString());
        assertEquals(shifts.goal(),screen.dial.goal);
    }
}
