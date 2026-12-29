package com.arjun.shifthours;

import android.app.Application;
import android.content.Intent;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static com.arjun.shifthours.GeoFenceEngine.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w320dp-h675dp-xhdpi")
public class TrackingTest {
    Application app;
    GeoPrefs prefs;
    ShiftStore shifts;

    @Before public void initialize(){
        app=RuntimeEnvironment.getApplication();
        prefs=new GeoPrefs(app);
        prefs.p.edit().clear().commit();
        app.getSharedPreferences("shifts",0).edit().clear().commit();
        shifts=new ShiftStore(app);
    }

    @Test public void controlsSupportNarrowScreensAndOvernightWindows(){
        GeoActivity screen=Robolectric.buildActivity(GeoActivity.class).setup().get();
        TrackingOptions settings=ReflectionHelpers.getField(screen,"options");
        assertEquals(TrackingPolicy.BALANCED,settings.selected().mode);
        assertFalse(settings.selected().motion);
        assertFalse(settings.selected().schedule);
        settings.modes[0].performClick();
        settings.schedule.performClick();
        settings.motion.performClick();
        assertEquals(View.VISIBLE,settings.window.getVisibility());
        settings.from=1320;settings.to=360;
        settings.days[5].performClick();
        assertEquals(63,settings.selected().days);
        prefs.policy(settings.selected());
        assertTrue(prefs.policy().motion);
        assertEquals(TrackingPolicy.SAVER,prefs.policy().mode);
        assertEquals(1320,prefs.policy().start);
        settings.mask=0;
        assertThrows(IllegalArgumentException.class,settings::selected);
    }

    @Test public void manualTapWinsAndDuplicatesAreIgnored(){
        long now=System.currentTimeMillis();
        prefs.setEnabled(true);
        shifts.start(now-120000);
        shifts.stop(now-30000);
        GeoMonitorService.confirm(app,prefs,new Event(UNKNOWN,INSIDE,now-60000));
        assertEquals(0,shifts.active());
        assertTrue(prefs.lastEvent().contains("manual"));
        GeoMonitorService.confirm(app,prefs,new Event(UNKNOWN,INSIDE,now-100));
        assertEquals(0,shifts.active());
        assertEquals(1,shifts.history().size());
    }

    @Test public void scheduleCannotCutOffAnActiveShift(){
        prefs.setEnabled(true);
        prefs.policy(new TrackingPolicy(1,true,0,480,1260,false));
        assertFalse(Tracking.awake(app,prefs));
        shifts.start(System.currentTimeMillis()-60000);
        assertTrue(Tracking.awake(app,prefs));
        GeoMonitorService.confirm(app,prefs,new Event(UNKNOWN,OUTSIDE,System.currentTimeMillis()-30000));
        assertTrue(shifts.active()>0);
        Tracking.pause(app);
        assertFalse(prefs.enabled());
        assertTrue(shifts.active()>0);
    }

    @Test public void arrivalAndDepartureAreRecordedOnce(){
        prefs.setEnabled(true);
        long now=System.currentTimeMillis();
        Event entry=new Event(UNKNOWN,INSIDE,now-3600000);
        GeoMonitorService.confirm(app,prefs,entry);
        assertEquals(now-3600000,shifts.active());
        Event exit=new Event(INSIDE,OUTSIDE,now-2000);
        GeoMonitorService.confirm(app,prefs,exit);
        GeoMonitorService.confirm(app,prefs,exit);
        assertEquals(0,shifts.active());
        assertEquals(1,shifts.history().size());
        assertEquals(now-2000,shifts.history().get(0).end);
        assertTrue(prefs.lastEvent().contains("departure"));
    }

    @Test public void uncertainCrossingKeepsManualShiftAndAvoidsRepeatedWarnings(){
        prefs.setEnabled(true);
        long initial=System.currentTimeMillis()-300000;
        shifts.start(initial);
        GeoMonitorService.uncertain(app,prefs,"Check arrival");
        GeoMonitorService.uncertain(app,prefs,"Repeated reading");
        assertTrue(prefs.lastEvent().contains("Check arrival"));
        assertEquals(initial,shifts.active());
        assertEquals(0,shifts.history().size());
    }

    @Test public void pausedAndStaleCallbacksDoNothing(){
        prefs.setEnabled(true);
        int old=prefs.invalidate();
        prefs.invalidate();
        Intent signal=new Intent(Tracking.FENCE).putExtra("generation",old);
        new TrackingReceiver().onReceive(app,signal);
        assertEquals(0,prefs.tally("signals"));
        prefs.setEnabled(false);
        GeoMonitorService.confirm(app,prefs,new Event(UNKNOWN,INSIDE,System.currentTimeMillis()-60000));
        assertEquals(0,shifts.active());
    }
}
