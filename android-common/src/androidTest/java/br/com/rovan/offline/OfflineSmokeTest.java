package br.com.rovan.offline;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.webkit.WebView;
import android.widget.FrameLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Run on Android 12 with network disabled before either app is launched. */
@RunWith(AndroidJUnit4.class)
public class OfflineSmokeTest {
    private final AtomicReference<WebView> web = new AtomicReference<>();

    private ActivityScenario<Activity> launch() {
        Context context = ApplicationProvider.getApplicationContext();
        Intent intent = new Intent().setClassName(context.getPackageName(), context.getPackageName() + ".MainActivity");
        ActivityScenario<Activity> scenario = ActivityScenario.launch(intent);
        scenario.onActivity(activity -> {
            FrameLayout content = activity.findViewById(android.R.id.content);
            FrameLayout root = (FrameLayout) content.getChildAt(0);
            web.set((WebView) root.getChildAt(0));
        });
        return scenario;
    }

    private String js(String expression) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<String> value = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
            web.get().evaluateJavascript(expression, result -> { value.set(result); done.countDown(); }));
        assertTrue("WebView JavaScript callback", done.await(10, TimeUnit.SECONDS));
        return value.get();
    }

    private void await(String expression) throws Exception {
        long until = System.currentTimeMillis() + 20000;
        String result;
        do {
            result = js(expression);
            if ("true".equals(result)) return;
            Thread.sleep(200);
        } while (System.currentTimeMillis() < until);
        fail("JavaScript condition did not become true: " + expression + " -> " + result);
    }

    @Test public void opensFromApkAndKeepsRecordsAfterClosing() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        boolean campo = context.getPackageName().endsWith("campo");
        try (ActivityScenario<Activity> scenario = launch()) {
            await("document.readyState === 'complete' && typeof Android !== 'undefined' && typeof Android.saveJson === 'function'");
            assertEquals("true", js("location.hostname === 'appassets.androidplatform.net'"));
            if (campo) {
                await("typeof db !== 'undefined' && db !== null && document.getElementById('orderList').children.length > 0");
                js("document.getElementById('newOrderBtn').click(); true");
                js("document.querySelector('[name=clientName]').value='Teste offline ROVAN';"
                        + "document.querySelector('[name=address]').value='Local de teste';"
                        + "document.querySelector('[name=serviceDescription]').value='Teste de persistência';"
                        + "current.photos.final=[{id:'test-photo',data:'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aP1sAAAAASUVORK5CYII=',takenAt:new Date().toISOString(),name:'teste.png'}];"
                        + "document.getElementById('saveBtn').click(); true");
                await("document.getElementById('saveState').textContent.indexOf('Salvo às') >= 0");
                assertEquals("true", js("JSON.parse(JSON.stringify(current)).photos.final.length===1"));
            } else {
                await("typeof calculate === 'function' && document.querySelector('[name=date]').value.length > 0");
                js("document.querySelector('[name=client]').value='Teste offline ROVAN';document.getElementById('saveBtn').click();true");
                await("localStorage.getItem('rovan-orcamentos').indexOf('Teste offline ROVAN') >= 0");
            }
        }
        try (ActivityScenario<Activity> scenario = launch()) {
            if (campo) {
                await("document.getElementById('orderList') && document.getElementById('orderList').textContent.indexOf('Teste offline ROVAN') >= 0");
                js("document.querySelector('#orderList [data-edit]').click();true");
                await("typeof current !== 'undefined' && current && current.photos.final.length === 1");
            } else {
                await("document.querySelector('[name=client]') && document.querySelector('[name=client]').value === 'Teste offline ROVAN'");
            }
            assertEquals("true", js("typeof Android.printPage === 'function' && Android.isNativeApp()"));
        }
    }
}
