package androidx.test.platform.app;

import android.app.Instrumentation;
import android.os.Bundle;

public class InstrumentationRegistry {
    static Instrumentation i;
    static Bundle b;
    public static void registerInstance(Instrumentation x,Bundle y){i=x;b=y;}
    public static Instrumentation getInstrumentation(){return i;}
    public static Bundle getArguments(){return b;}
}
