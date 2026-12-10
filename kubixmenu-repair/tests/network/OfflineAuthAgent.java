import java.lang.instrument.*;
import java.security.ProtectionDomain;
import org.objectweb.asm.*;
public class OfflineAuthAgent {
 public static void premain(String args, Instrumentation ins) {
  ins.addTransformer(new ClassFileTransformer(){
   @Override public byte[] transform(Module mod, ClassLoader loader, String name, Class<?> cls, ProtectionDomain pd, byte[] bytes){
    if (!"org/cloudburstmc/protocol/bedrock/util/EncryptionUtils".equals(name)) return null;
    ClassReader r=new ClassReader(bytes); ClassWriter w=new ClassWriter(r,ClassWriter.COMPUTE_MAXS);
    r.accept(new ClassVisitor(Opcodes.ASM9,w){
     @Override public MethodVisitor visitMethod(int access,String n,String desc,String sig,String[] ex){
      if ((n.equals("getDiscoveryData") || n.equals("getOpenIdConfiguration")) && desc.equals("()Ljava/util/Map;")) {
       MethodVisitor mv=super.visitMethod(access,n,desc,sig,ex); mv.visitCode();
       if(n.equals("getDiscoveryData")) mv.visitMethodInsn(Opcodes.INVOKESTATIC,"java/util/Map","of","()Ljava/util/Map;",true);
       else { mv.visitLdcInsn("jwks_uri"); mv.visitLdcInsn("https://offline.invalid/jwks"); mv.visitLdcInsn("issuer"); mv.visitLdcInsn("offline-test"); mv.visitMethodInsn(Opcodes.INVOKESTATIC,"java/util/Map","of","(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/Map;",true); }
       mv.visitInsn(Opcodes.ARETURN);mv.visitMaxs(0,0);mv.visitEnd(); return null;
      }return super.visitMethod(access,n,desc,sig,ex);
     }
    },0);System.err.println("OFFLINE TEST AGENT ENABLED; NEVER USE ON PRODUCTION");return w.toByteArray();
   }
  });
 }
}
