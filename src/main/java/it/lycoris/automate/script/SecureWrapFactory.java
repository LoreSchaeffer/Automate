package it.lycoris.automate.script;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.WrapFactory;

/**
 * Custom WrapFactory that injects security checks into the Rhino engine.
 * Ensures that all Java objects exposed to scripts are wrapped in a SecureNativeJavaObject.
 */
public class SecureWrapFactory extends WrapFactory {
    @Override
    public Scriptable wrapAsJavaObject(Context cx, Scriptable scope, Object javaObject, Class<?> staticType) {
        return new SecureNativeJavaObject(scope, javaObject, staticType);
    }
}
