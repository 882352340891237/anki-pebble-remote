package androidx.test.espresso;

import java.util.*;

public class IdlingRegistry {
    static IdlingRegistry i=new IdlingRegistry();
    public static IdlingRegistry getInstance(){return i;}
    public Collection<IdlingResource> getResources(){return new ArrayList<>();}
    public Collection<android.os.Looper> getLoopers(){return new ArrayList<>();}
}
