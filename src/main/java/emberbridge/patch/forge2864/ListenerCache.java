package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;

import static java.lang.constant.ConstantDescs.CD_void;

final class ListenerCache {
    private static final ClassDesc SLOT = ClassDesc.of("net.minecraftforge.fml.common.eventhandler.ListenerList$ListenerListInst");
    private static final ClassDesc LISTENERS = ClassDesc.of("net.minecraftforge.fml.common.eventhandler.IEventListener").arrayType();
    private static final MethodTypeDesc VOID = MethodTypeDesc.of(CD_void);
    private static final String ON_REMOVAL = "emberbridge$refreshAfterRemoval";

    static void apply(ClassBuilder builder, ClassElement element) {
        if (element instanceof MethodModel method && method.methodName().equalsString("unregister")) {
            builder.transformMethod(method, MethodTransform.transformingCode(ListenerCache::redirectInvalidation));
        } else {
            builder.with(element);
            if (element instanceof MethodModel method && method.methodName().equalsString("forceRebuild")) {
                // Reuse Forge's traversal of child events, including inherited listeners.
                builder.withMethod(ON_REMOVAL, VOID, ClassFile.ACC_PRIVATE | ClassFile.ACC_SYNTHETIC,
                        m -> m.transformCode(method.code().orElseThrow(), ListenerCache::refreshCachedLists));
            }
        }
    }

    private static void redirectInvalidation(CodeBuilder code, CodeElement element) {
        if (element instanceof InvokeInstruction call && call.owner().asSymbol().equals(SLOT)
                && call.name().equalsString("forceRebuild")) {
            code.invokespecial(SLOT, ON_REMOVAL, VOID);
        } else {
            code.with(element);
        }
    }

    private static void refreshCachedLists(CodeBuilder code, CodeElement element) {
        redirectInvalidation(code, element);
        if (element instanceof FieldInstruction field && field.opcode() == Opcode.PUTFIELD
                && field.name().equalsString("rebuild")) {
            Label uncached = code.newLabel();
            code.aload(0).getfield(SLOT, "listeners", LISTENERS).ifnull(uncached)
                    .aload(0).invokespecial(SLOT, "buildCache", VOID).labelBinding(uncached);
        }
    }
}
