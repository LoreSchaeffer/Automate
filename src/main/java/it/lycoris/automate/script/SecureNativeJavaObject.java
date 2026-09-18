package it.lycoris.automate.script;

import it.lycoris.automate.script.api.AutomateSecurityRegistry;
import org.mozilla.javascript.NativeJavaObject;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.lc.type.TypeInfo;
import org.mozilla.javascript.lc.type.TypeInfoFactory;

/**
 * A customized NativeJavaObject that checks the AutomateSecurityRegistry before
 * granting access to a property or method.
 */
public class SecureNativeJavaObject extends NativeJavaObject {

    public SecureNativeJavaObject(Scriptable scope, Object javaObject, Class<?> staticType) {
        super(scope, javaObject, staticType == null ? TypeInfo.NONE : TypeInfoFactory.GLOBAL.create(staticType));
    }

    @Override
    public Object get(String name, Scriptable start) {
        if (unwrap() != null) {
            String className = unwrap().getClass().getName();
            if (AutomateSecurityRegistry.isBlocked(className, name)) {
                throw new SecurityException("Access to member '" + name + "' on class '" + className + "' is blocked by security policy.");
            }
        }
        return super.get(name, start);
    }
}
