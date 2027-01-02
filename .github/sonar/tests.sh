#!/usr/bin/env bash
# Instrument the analysis test JVMs only. Each target has its own Loom classes and execution data.
set -euo pipefail
dir=build/sonar
for jar in agent cli; do
  classifier=nodeps
  if [[ $jar == agent ]]; then classifier=runtime; fi
  path="org/jacoco/org.jacoco.$jar/0.8.14/org.jacoco.$jar-0.8.14-$classifier.jar"
  # Hosted runners can share a Maven Central rate limit. Both sources use the pins below.
  if ! curl --proto '=https' --proto-redir '=https' -fsSL --retry 2 --max-time 60 \
      "https://repo.maven.apache.org/maven2/$path" -o "$dir/$jar.jar"; then
    curl --proto '=https' --proto-redir '=https' -fsSL --retry 2 --max-time 60 \
      "https://maven-central.storage-download.googleapis.com/maven2/$path" -o "$dir/$jar.jar"
  fi
done
sha256sum -c <<'CHECKSUMS'
3fb76eea65f81bd9415202bab34b6571728841dff1ab8e6bbe81adc2e299face  build/sonar/agent.jar
811c7f8c6b358c5d68a8973cfa867f6892be7a671b697a4b13c4b447e6daf75c  build/sonar/cli.jar
CHECKSUMS

run_test() {
  local name=$1
  shift
  echo "Testing $mc $name $*"
  # Keep short-lived, isolated test JVMs on the low-overhead JIT tier.
  java -XX:TieredStopAtLevel=1 -Xmx1g "$@" "-javaagent:$(cat "$out/mockito")" \
    "-javaagent:$dir/agent.jar=destfile=$out/tests.exec,includes=io.github.hiveko.presentationtweaks.*" \
    -cp "$(cat "$out/${runtime_file}")" org.junit.platform.console.ConsoleLauncher execute \
    --disable-banner --disable-ansi-colors --details=summary --fail-if-no-tests \
    --select-class "io.github.hiveko.presentationtweaks.$name" || failures+=("$mc $name $*")
}

run_version() {
  local mc=$1 out runtime_file=runtime
  out="$dir/$mc"
  : > "$out/tests.exec"
  if [[ $mc == 1.21.1 || $mc == 1.21.11 || $mc == 26.1.2 ]]; then
    run_test bloom.TerrainSwitchTest -Dorg.lwjgl.opengl.explicitInit=true
  elif [[ $mc == 26.2 ]]; then
    run_test bloom.TerrainVariantTest
  fi
  if [[ $mc == 1.21.11 ]]; then run_test bloom.FrameBackingTest; fi
  if [[ $mc == 26.* ]]; then run_test bloom.ItemMarkColourTest; fi
  if [[ $mc == 26.3 ]]; then
    runtime_file=runtime-prefixed run_test bloom.MeshWriterTest -Dbloom.prefixedWriter=true
  fi
  run_test bloom.BlockGlowTest
  run_test ClientAdapterTest
  run_test halo.SkyHaloTest
  run_test skyfade.config.HorizonReloadTest
  if [[ $mc != 26.4 ]]; then
    run_test bloom.MeshWriterTest
    run_test skyfade.HorizonGeometryTest
  fi
  if [[ $mc == 26.1.2 || $mc == 26.2 || $mc == 26.3 ]]; then
    run_test skyfade.HorizonRendererTest
    run_test skyfade.WaterCoverTest
  fi
  if [[ $mc == 26.2 || $mc == 26.3 ]]; then
    run_test skyfade.SkyCopyTest
  fi
  if [[ $mc == 1.21.1 ]]; then
    run_test skyfade.LegacyFogTest -Dorg.lwjgl.opengl.explicitInit=true
    run_test fxaa.LegacyFxaaTest -Dorg.lwjgl.opengl.explicitInit=true
    run_test fxaa.LegacyBloomTest -Dorg.lwjgl.opengl.explicitInit=true
    run_test bloom.LegacyShaderTest -Dorg.lwjgl.opengl.explicitInit=true
    run_test bloom.LegacyMarksTest -Dorg.lwjgl.opengl.explicitInit=true
    run_test bloom.BloomShadersTest
    run_test bloom.MarkQueueTest
  else
    run_test CallbackTest
    if [[ $mc != 26.4 ]]; then run_test skyfade.FogHookTest; fi
    run_test fxaa.VignetteInputTest
    run_test fxaa.VignetteFinderTest
  fi
  if [[ $mc == 1.21.11 || $mc == 26.1.2 || $mc == 26.2 ]]; then
    run_test fxaa.FxaaFrameTest
    run_test fxaa.BloomPassTest
    run_test bloom.MarkPipelineTest
    run_test bloom.PrecisionTest -Dorg.lwjgl.opengl.explicitInit=true
    run_test fxaa.BloomLifecycleTest
    run_test fxaa.DepthCaptureTest
    run_test bloom.BloomShaderCopyTest
    run_test skyfade.CloudAllocationTest
    run_test skyfade.CloudViewTest -Dorg.lwjgl.opengl.explicitInit=true
    run_test skyfade.CloudPassTest
    run_test skyfade.CloudTargetTest
  elif [[ $mc == 26.3 || $mc == 26.4 ]]; then
    run_test fxaa.UniformTest
    run_test bloom.PipelineTest
    run_test bloom.GlowTest
    run_test bloom.CreatureGlowTest
    run_test bloom.FeatureTest
    run_test bloom.DrawHookTest
    run_test bloom.PackEmissionTest
    run_test bloom.MarkTypesTest
    run_test bloom.ShaderHooksTest
    run_test bloom.MarkMeshTest
    run_test bloom.MarkShadersTest
    run_test bloom.BloomShaderTest
    run_test fxaa.BloomPassTest "-Dbloom.chain=platform/mc$mc/resources/assets/presentation-tweaks/post_effect/bloom_fxaa.json"
    run_test bloom.BloomTerrainChecksTest
  fi
  if [[ $mc == 1.21.11 || $mc == 26.1.2 ]]; then
    run_test bloom.MarkQueueTest
    run_test skyfade.SkyGlTest -Dorg.lwjgl.opengl.explicitInit=true
  elif [[ $mc == 26.2 ]]; then
    run_test skyfade.TerrainShaderTest
  elif [[ $mc == 26.3 ]]; then
    run_test bloom.WorldFormatTest
    run_test skyfade.CloudRenderTest
    run_test skyfade.SkyExtrasTest
    run_test skyfade.DistantFogTest
    # The supported version and preload route are cached once at class initialization.
    for version in 0.9.2 0.9.3-beta.1 0.9.3 0.9.4 unsupported; do
      run_test bloom.SodiumPreloadTest "-Dbloom.sodium=$version"
    done
  elif [[ $mc == 26.4 ]]; then
    run_test bloom.BloomSettingsTest
    run_test bloom.BloomTerrainSourceTest
    run_test skyfade.ShaderPatchTest
    run_test screen.ScreenTest -Dscreen.vanilla=true
    run_test screen.ScreenTest -Dscreen.vanilla=false
    run_test bloom.PreloadTest
    run_test bloom.SeeThroughMarksTest
    run_test fxaa.EffectTest "-Dbloom.chain=platform/mc$mc/resources/assets/presentation-tweaks/post_effect/bloom_fxaa.json"
    run_test skyfade.SkyPolicyTest
    run_test skyfade.WaterHazeTest
    run_test light.ExplosionLightTest
    run_test gui.ButtonFocusTest
    run_test skyfade.config.ColdSettingsTest
    run_test fxaa.ShaderPackTest
    run_test skyfade.TerrainPassTest
    run_test skyfade.OptionalFogTest
    run_test SettingsTest
    run_test fire.SodiumFireTest
    run_test fire.FireOffsetTest
    run_test fire.TightFireTest
    run_test skyfade.VanillaFogAddonTest
  fi
  java -jar "$dir/cli.jar" report "$out/tests.exec" --classfiles "$out/main" --xml "$out/jacoco.xml"
}

# Separate JVMs already isolate globals. Keep a single writer per execution file and
# capture each group's output together so failures still show their full context.
run_group() {
  local failures=() version
  for version in "$@"; do
    run_version "$version"
  done
  if (( ${#failures[@]} )); then
    printf 'Failed suite %s\n' "${failures[@]}" >&2
    return 1
  fi
}

run_group 1.21.1 26.4 > "$dir/current-tests.log" 2>&1 &
current=$!
run_group 1.21.11 26.1.2 26.2 26.3 > "$dir/previous-tests.log" 2>&1 &
previous=$!
failed=0
wait "$current" || failed=1
wait "$previous" || failed=1
cat "$dir/current-tests.log" "$dir/previous-tests.log"
if (( failed )); then
  exit 1
fi
