package emberbridge.patch.forge2864;

import java.lang.classfile.*;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;

final class StateTableBuild implements CodeTransform {
    private static final ClassDesc STATE = ClassDesc.of("net.minecraft.block.state.BlockStateContainer$StateImplementation");
    private static final ClassDesc KEY = ClassDesc.of("emberbridge.bridge.StateLookupKey");
    private static final ClassDesc PROPERTIES = ClassDesc.of("com.google.common.collect.ImmutableMap");
    private int keySlot, propertySlot, valueSlot;

    static final ClassTransform PATCH = ClassTransform.transformingMethodBodies(
            m -> m.methodName().equalsString("func_177235_a")
                    && m.code().stream().flatMap(CodeModel::elementStream).anyMatch(StateTableBuild::propertyCopy),
            CodeTransform.ofStateful(StateTableBuild::new));

    private static boolean propertyCopy(CodeElement e) {
        return e instanceof InvokeInstruction call && call.owner().asSymbol().equals(STATE)
                && call.name().equalsString("func_177236_b");
    }

    public void atStart(CodeBuilder c) {
        keySlot = c.allocateLocal(TypeKind.REFERENCE);
        propertySlot = c.allocateLocal(TypeKind.REFERENCE);
        valueSlot = c.allocateLocal(TypeKind.REFERENCE);
        c.new_(KEY).dup().aload(0).getfield(STATE, "field_177237_b", PROPERTIES).aload(1)
                .invokespecial(KEY, "<init>", MethodTypeDesc.ofDescriptor("(Ljava/util/Map;Ljava/util/Map;)V"))
                .astore(keySlot);
    }

    public void accept(CodeBuilder c, CodeElement e) {
        if (propertyCopy(e)) {
            // Replace state.getPropertiesWithValue(property, value) at the Map.get call site.
            c.astore(valueSlot).astore(propertySlot).pop();
            c.aload(keySlot).aload(propertySlot).aload(valueSlot).invokevirtual(KEY, "withValue",
                    MethodTypeDesc.ofDescriptor("(Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/Map;"));
        } else c.with(e);
    }
}
