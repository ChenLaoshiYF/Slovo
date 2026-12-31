// API 29+. Compile for one accelerator explicitly; never report NNAPI CPU/GPU
// results as an NPU measurement. Unsupported devices keep the standalone CPU path.
#include <jni.h>
#include <android/NeuralNetworks.h>
#include <array>
#include <algorithm>
#include <cstdint>
#include <cmath>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace {
constexpr uint32_t D=96;
std::mutex operation;
struct Index {
    ANeuralNetworksModel* graph=nullptr;
    ANeuralNetworksCompilation* run=nullptr;
    uint32_t n=0;
    std::string device;
    std::vector<float> weights,bias;
    ~Index(){
        if(run)ANeuralNetworksCompilation_free(run);
        if(graph)ANeuralNetworksModel_free(graph);
    }
    bool build(JNIEnv* env,jbyteArray matrix,jfloatArray scale){
        n=env->GetArrayLength(scale);
        if(!n || n>50000 || uint32_t(env->GetArrayLength(matrix))!=n*D)return false;
        std::vector<jbyte> b(n*D);
        std::vector<float> mul(n);
        env->GetByteArrayRegion(matrix,0,n*D,b.data());
        env->GetFloatArrayRegion(scale,0,n,mul.data());
        if(env->ExceptionCheck())return false;
        weights.resize(n*D);
        bias.resize(n,0.f);
        for(uint32_t i=0;i<n;i++){
            if(!std::isfinite(mul[i])||mul[i]<=0||mul[i]>1)return false;
            for(uint32_t k=0;k<D;k++)weights[i*D+k]=float(b[i*D+k])*mul[i];
        }
        if(ANeuralNetworksModel_create(&graph))return false;
        uint32_t x[]={1,D},w[]={n,D},arr[]={n},y[]={1,n};
        ANeuralNetworksOperandType types[]={
            {ANEURALNETWORKS_TENSOR_FLOAT32,2,x,0,0},
            {ANEURALNETWORKS_TENSOR_FLOAT32,2,w,0,0},
            {ANEURALNETWORKS_TENSOR_FLOAT32,1,arr,0,0},
            {ANEURALNETWORKS_INT32,0,nullptr,0,0},
            {ANEURALNETWORKS_TENSOR_FLOAT32,2,y,0,0}};
        for(auto& t:types)if(ANeuralNetworksModel_addOperand(graph,&t))return false;
        const int32_t act=ANEURALNETWORKS_FUSED_NONE;
        const uint32_t ins[]={0,1,2,3},outs[]={4};
        return !(ANeuralNetworksModel_setOperandValue(graph,1,weights.data(),weights.size()*sizeof(float))||
                 ANeuralNetworksModel_setOperandValue(graph,2,bias.data(),bias.size()*sizeof(float))||
                 ANeuralNetworksModel_setOperandValue(graph,3,&act,sizeof(act))||
                 ANeuralNetworksModel_addOperation(graph,ANEURALNETWORKS_FULLY_CONNECTED,4,ins,1,outs)||
                 ANeuralNetworksModel_identifyInputsAndOutputs(graph,1,ins,1,outs)||
                 ANeuralNetworksModel_relaxComputationFloat32toFloat16(graph,true)||
                 ANeuralNetworksModel_finish(graph));
    }
    bool compile(ANeuralNetworksDevice* dev){
        const ANeuralNetworksDevice* target[]={dev};
        bool supported=false;
        if(ANeuralNetworksModel_getSupportedOperationsForDevices(graph,target,1,&supported)||!supported)return false;
        ANeuralNetworksCompilation* candidate=nullptr;
        if(ANeuralNetworksCompilation_createForDevices(graph,target,1,&candidate))return false;
        if(ANeuralNetworksCompilation_setPreference(candidate,ANEURALNETWORKS_PREFER_FAST_SINGLE_ANSWER)||
           ANeuralNetworksCompilation_finish(candidate)){
            ANeuralNetworksCompilation_free(candidate);
            return false;
        }
        const char* name=nullptr;
        if(ANeuralNetworksDevice_getName(dev,&name)||!name){ANeuralNetworksCompilation_free(candidate);return false;}
        run=candidate;
        device=std::string(name).substr(0,72);
        for(char& c:device)if((uint8_t)c<32||(uint8_t)c>=127)c='?';
        return true;
    }
    jfloatArray execute(JNIEnv* env,jfloatArray q){
        if(!q||env->GetArrayLength(q)!=D)return nullptr;
        std::array<float,D> input{};
        std::vector<float> output(n);
        env->GetFloatArrayRegion(q,0,D,input.data());
        if(env->ExceptionCheck())return nullptr;
        for(auto x:input)if(!std::isfinite(x)||std::abs(x)>1.01f)return nullptr;
        ANeuralNetworksExecution *job=nullptr;
        if(ANeuralNetworksExecution_create(run,&job))return nullptr;
        const bool ok=!(ANeuralNetworksExecution_setInput(job,0,nullptr,input.data(),D*sizeof(float))||
                        ANeuralNetworksExecution_setOutput(job,0,nullptr,output.data(),output.size()*sizeof(float))||
                        ANeuralNetworksExecution_compute(job));
        ANeuralNetworksExecution_free(job);
        if(!ok)return nullptr;
        for(auto x:output)if(!std::isfinite(x)||std::abs(x)>1.02f)return nullptr;
        auto result=env->NewFloatArray(n);
        if(result)env->SetFloatArrayRegion(result,0,n,output.data());
        return result;
    }
};
std::unique_ptr<Index> current;
static std::vector<ANeuralNetworksDevice*> candidates(){
    std::vector<ANeuralNetworksDevice*> out;
    uint32_t count=0;
    if(ANeuralNetworks_getDeviceCount(&count))return out;
    for(uint32_t i=0;i<count;i++){
        ANeuralNetworksDevice* d=nullptr;int32_t type=0;
        if(ANeuralNetworks_getDevice(i,&d)||ANeuralNetworksDevice_getType(d,&type))continue;
        if(type==ANEURALNETWORKS_DEVICE_ACCELERATOR)out.push_back(d);
    }
    return out;
}
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_tingye_reader_ExampleDriver_count(JNIEnv*,jclass){
    return static_cast<jint>(candidates().size());
}
extern "C" JNIEXPORT jstring JNICALL
Java_studio_tingye_reader_ExampleDriver_prepare(JNIEnv* env,jclass,jbyteArray matrix,jfloatArray scale){
    if(!matrix||!scale)return nullptr;
    std::lock_guard<std::mutex> lock(operation);
    if(!current){
        auto drivers=candidates();
        if(drivers.empty())return nullptr;
        auto model=std::make_unique<Index>();
        if(!model->build(env,matrix,scale))return nullptr;
        for(auto dev:drivers)if(model->compile(dev)){current=std::move(model);break;}
    }
    return current?env->NewStringUTF(current->device.c_str()):nullptr;
}
extern "C" JNIEXPORT jfloatArray JNICALL
Java_studio_tingye_reader_ExampleDriver_scores(JNIEnv* env,jclass,jfloatArray input){
    std::lock_guard<std::mutex> lock(operation);
    return current?current->execute(env,input):nullptr;
}
extern "C" JNIEXPORT void JNICALL
Java_studio_tingye_reader_ExampleDriver_close(JNIEnv*,jclass){
    std::lock_guard<std::mutex> lock(operation);
    current.reset();
}
