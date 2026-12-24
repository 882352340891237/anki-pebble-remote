package com.reviewremote.tests;

import org.junit.runners.model.FrameworkMethod;
import org.junit.runners.model.InitializationError;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.internal.bytecode.InstrumentationConfiguration;

/**
 * Gives every test its own copy of all classes, as if the app had just been installed and started. The app keeps
 * its state in static fields, which would otherwise leak from one test into the next.
 */
public class FreshProcessRunner extends RobolectricTestRunner {
    public FreshProcessRunner(Class<?> test) throws InitializationError {
        super(test);
    }

    @Override
    protected InstrumentationConfiguration createClassLoaderConfig(FrameworkMethod method) {
        // Robolectric reuses classes between tests with an equal configuration: a made-up entry makes it differ.
        return new InstrumentationConfiguration.Builder(super.createClassLoaderConfig(method))
                .addInstrumentedPackage("only.for." + method.getDeclaringClass().getSimpleName() + "." + method.getName())
                .build();
    }
}
