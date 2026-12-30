// SPDX-License-Identifier: GPL-2.0-or-later
// O que o Forja pede ao Dolphin e a versão Android dele não oferece: a pasta de texturas e a de mods de cada jogo, e a velocidade medida.
// Entra em Source/Android/jni (nucleo-dolphin.yml). O lado Kotlin é app.forja.dolphin.Motor.

#include <string>

#include <jni.h>

#include "Common/FileUtil.h"
#include "Core/Core.h"
#include "Core/System.h"
#include "VideoCommon/PerformanceMetrics.h"
#include "jni/AndroidCommon/AndroidCommon.h"

extern "C" {

JNIEXPORT void JNICALL Java_app_forja_dolphin_Motor_pastas(JNIEnv* env, jclass, jstring texturas,
                                                           jstring mods)
{
  if (texturas)
    File::SetUserPath(D_HIRESTEXTURES_IDX, GetJString(env, texturas));
  if (mods)
    File::SetUserPath(D_RIIVOLUTION_IDX, GetJString(env, mods));
}

// quadros por segundo, telas por segundo, velocidade (1 = a do console), velocidade que daria sem esperar
JNIEXPORT void JNICALL Java_app_forja_dolphin_Motor_mede(JNIEnv* env, jclass, jdoubleArray saida)
{
  if (env->GetArrayLength(saida) < 4)
    return;
  const PerformanceMetrics& m = Core::System::GetInstance().GetPerfMetrics();
  const jdouble v[4] = {m.GetFPS(), m.GetVPS(), m.GetSpeed(), m.GetMaxSpeed()};
  env->SetDoubleArrayRegion(saida, 0, 4, v);
}

// 0 desligado, 1 ligando, 2 rodando, 3 em pausa, 4 desligando
JNIEXPORT jint JNICALL Java_app_forja_dolphin_Motor_estado(JNIEnv*, jclass)
{
  switch (Core::GetState(Core::System::GetInstance()))
  {
  case Core::State::Starting:
    return 1;
  case Core::State::Running:
    return 2;
  case Core::State::Paused:
    return 3;
  case Core::State::Stopping:
    return 4;
  default:
    return 0;
  }
}
}
