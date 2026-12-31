#include <jni.h>
#include <cmath>
#include <cstdint>
#include <vector>
#if defined(__aarch64__)
#include <arm_neon.h>
#endif

namespace {
constexpr int D = 96;
inline int32_t dot(const int8_t *a,const int8_t *b) {
#if defined(__aarch64__)
    int32x4_t accum = vdupq_n_s32(0);
    for (int k=0;k<D;k+=16) {
        const int8x16_t u=vld1q_s8(a+k),v=vld1q_s8(b+k);
        accum=vpadalq_s16(accum,vmull_s8(vget_low_s8(u),vget_low_s8(v)));
        accum=vpadalq_s16(accum,vmull_high_s8(u,v));
    }
    return vaddvq_s32(accum);
#else
    int32_t sum=0;
    for (int k=0;k<D;k++) sum+=int(a[k])*int(b[k]);
    return sum;
#endif
}
}
// Query and sentence vectors are signed int8, [-127,127]. No driver dependency.
extern "C" JNIEXPORT jintArray JNICALL
Java_studio_tingye_reader_VectorCpu_dot(JNIEnv *env,jclass,jbyteArray rows,jbyteArray query) {
    if (!rows || !query || env->GetArrayLength(query)!=D) return nullptr;
    const int size=env->GetArrayLength(rows);
    if (size<=0 || size%D || size>100000*D) return nullptr;
    int8_t q[D];
    env->GetByteArrayRegion(query,0,D,q);
    std::vector<jint> out(size/D);
    const auto* matrix=static_cast<int8_t*>(env->GetPrimitiveArrayCritical(rows,nullptr));
    if (!matrix) return nullptr;
    for (int i=0;i<size/D;++i) out[i]=dot(matrix+D*i,q);
    env->ReleasePrimitiveArrayCritical(rows,const_cast<int8_t*>(matrix),JNI_ABORT);
    auto result=env->NewIntArray(size/D);
    if (result)env->SetIntArrayRegion(result,0,size/D,out.data());
    return result;
}
