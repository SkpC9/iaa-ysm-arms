param(
    [string]$PackRoot = $env:PACK_ROOT,
    [string]$MinecraftHome = $env:MINECRAFT_HOME,
    [string]$JavaHome = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($PackRoot)) { throw 'Missing -PackRoot (or PACK_ROOT).' }
if ([string]::IsNullOrWhiteSpace($MinecraftHome)) { throw 'Missing -MinecraftHome (or MINECRAFT_HOME).' }
if ([string]::IsNullOrWhiteSpace($JavaHome)) { throw 'Missing -JavaHome (or JAVA_HOME).' }

$project = Split-Path -Parent $PSScriptRoot
$jarPath = Join-Path $project 'dist\iaa_ysm_arms-1.0.0.jar'
$javap = Join-Path $JavaHome 'bin\javap.exe'
$jarTool = Join-Path $JavaHome 'bin\jar.exe'
$mods = Join-Path $PackRoot 'mods'
$iaa = Join-Path $mods '[Iron的武备与巧械] irons_artifice-1.21.1-1.2.0.jar'
$ysm = Join-Path $mods '[是，史蒂夫模型] ysm-2.6.5-neoforge+mc1.21.1-release.jar'
$spongeMixin = Join-Path $MinecraftHome 'libraries\net\fabricmc\sponge-mixin\0.16.4+mixin.0.8.7\sponge-mixin-0.16.4+mixin.0.8.7.jar'

function Assert-Contains([string]$text, [string]$needle, [string]$label) {
    if (-not $text.Contains($needle)) {
        throw "Contract check failed: $label"
    }
}

if (-not (Test-Path -LiteralPath $jarPath -PathType Leaf)) {
    throw "Built JAR not found: $jarPath"
}

$entries = @(& $jarTool tf $jarPath)
foreach ($entry in @(
    'META-INF/neoforge.mods.toml',
    'iaa_ysm_arms.mixins.json',
    'com/dsh/iaaysmarms/IaaYsmArms.class',
    'com/dsh/iaaysmarms/ArmConfig.class',
    'com/dsh/iaaysmarms/ArmPlacement.class',
    'com/dsh/iaaysmarms/YsmArmBridge.class',
    'com/dsh/iaaysmarms/YsmArmRenderer.class',
    'com/dsh/iaaysmarms/YsmModelGeometry.class',
    'com/dsh/iaaysmarms/mixin/GunInHandRendererMixin.class',
    'com/dsh/iaaysmarms/mixin/IaaArmMixinPlugin.class',
    'assets/iaa_ysm_arms/lang/en_us.json',
    'assets/iaa_ysm_arms/lang/zh_cn.json'
)) {
    if ($entries -notcontains $entry) {
        throw "JAR entry missing: $entry"
    }
}

# The injected method must exist, with exactly this descriptor, on the installed IAA build.
$iaaApi = ((& $javap -p -s -classpath $iaa 'io.redspace.irons_artifice.client.gun.GunInHandRenderer') -join "`n") -replace '\s+', ' '
$iaaNeedle = 'protected void handleFirstPersonHandRendering(com.mojang.blaze3d.vertex.PoseStack, software.bernie.geckolib.cache.object.GeoBone, net.minecraft.client.renderer.MultiBufferSource, float, int); descriptor: (Lcom/mojang/blaze3d/vertex/PoseStack;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lnet/minecraft/client/renderer/MultiBufferSource;FI)V'
Assert-Contains $iaaApi $iaaNeedle 'IAA 1.2.0 GunInHandRenderer.handleFirstPersonHandRendering descriptor'
$iaaCode = ((& $javap -c -p -classpath $iaa 'io.redspace.irons_artifice.client.gun.GunInHandRenderer') -join "`n") -replace '\s+', ' '
Assert-Contains $iaaCode 'FirstPersonArmsModel.forSkin:(Lnet/minecraft/client/resources/PlayerSkin$Model;)Lio/redspace/irons_artifice/client/gun/FirstPersonArmsModel;' 'IAA first-person skin-arm lookup invoked by the Mixin'

$mixinInfo = ((& $javap -v -p -classpath ($jarPath + ';' + $spongeMixin) 'com.dsh.iaaysmarms.mixin.GunInHandRendererMixin') -join "`n")
$mixinTarget = 'Lio/redspace/irons_artifice/client/gun/FirstPersonArmsModel;forSkin(Lnet/minecraft/client/resources/PlayerSkin$Model;)Lio/redspace/irons_artifice/client/gun/FirstPersonArmsModel;'
Assert-Contains $mixinInfo $mixinTarget 'compiled Mixin injection point'
Assert-Contains $mixinInfo 'value="INVOKE"' 'compiled Mixin injection kind'

# Verify that our reflection chain matches the actual YSM 2.6.5 arm geometry.
$ysmEvent = ((& $javap -c -p -classpath $ysm 'com.elfmcys.yesstevemodel.ooOOO000OO0Ooo0OoOooOOO0') -join "`n") -replace '\s+', ' '
Assert-Contains $ysmEvent 'OoooO0OO0000O00oo0Oo00OO.oOooO00OOooOO0ooo000o0o0:()Z' 'YSM model-ready flag'
Assert-Contains $ysmEvent 'OoooO0OO0000O00oo0Oo00OO.oo0o0Oooo0OOO00OOo0OO000:()Lcom/elfmcys/yesstevemodel/o0o0o00oo0OO0o000OOo0oo0;' 'YSM render context getter'
Assert-Contains $ysmEvent 'o0o0o00oo0OO0o000OOo0oo0.oOo0OO0O0o000OO0O000oo0o:()Lcom/elfmcys/yesstevemodel/o0Oo0o0o0OoooOooO0ooo0O0;' 'YSM render model getter'
Assert-Contains $ysmEvent 'o0Oo0o0o0OoooOooO0ooo0O0.oOoo00O0o0oO0o0oO00OO0O0:()Lcom/elfmcys/yesstevemodel/O0OOo0OoOoo0o0o0oO000o00;' 'YSM arm settings getter'
Assert-Contains $ysmEvent 'O0OOo0OoOoo0o0o0oO000o00.oOoo00O0o0oO0o0oO00OO0O0:()[F' 'YSM arm bone-parameter array'

$ysmArmModel = ((& $javap -p -classpath $ysm 'com.elfmcys.yesstevemodel.O0OOo0OoOoo0o0o0oO000o00') -join "`n") -replace '\s+', ' '
Assert-Contains $ysmArmModel 'public java.util.List<com.elfmcys.yesstevemodel.O0o0OoO0O0ooo0o0ooo0OOOo> oOo0OO0O0o000OO0O000oo0o()' 'YSM arm bone list'
Assert-Contains $ysmArmModel 'public float[] oOoo00O0o0oO0o0oO00OO0O0()' 'YSM arm bone parameter getter'

$ysmArmEvent = ((& $javap -c -p -classpath $ysm 'com.elfmcys.yesstevemodel.o00O00oo00O0o00OoOO0OOOo') -join "`n") -replace '\s+', ' '
Assert-Contains $ysmArmEvent 'HumanoidArm.LEFT:Lnet/minecraft/world/entity/HumanoidArm; 164: if_acmpne 171 167: iconst_1 168: goto 172 171: iconst_2 172: istore' 'YSM RenderArmEvent left=1/right=2 mask selection'
Assert-Contains $ysmArmEvent 'OoooOoo0o0000O0o00o0O0Oo.oOo0OO0O0o000OO0O000oo0o:' 'YSM RenderArmEvent native-arm call'

$ysmNative = ((& $javap -p -s -classpath $ysm 'com.elfmcys.yesstevemodel.OoooOoo0o0000O0o00o0O0Oo') -join "`n") -replace '\s+', ' '
$nativeNeedle = 'public static void oOo0OO0O0o000OO0O000oo0o(com.mojang.blaze3d.vertex.VertexConsumer, com.mojang.blaze3d.vertex.PoseStack$Pose, com.elfmcys.yesstevemodel.O0OOo0OoOoo0o0o0oO000o00, float[], float[], int, int, int, int, float, float, float, float); descriptor: (Lcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/elfmcys/yesstevemodel/O0OOo0OoOoo0o0o0oO000o00;[F[FIIIIFFFF)V'
Assert-Contains $ysmNative $nativeNeedle 'YSM 2.6.5 native arm renderer descriptor'

$ysmBone = ((& $javap -p -s -classpath $ysm 'com.elfmcys.yesstevemodel.O0o0OoO0O0ooo0o0ooo0OOOo') -join "`n") -replace '\s+', ' '
foreach ($getter in @(
    'public java.lang.String oOo0OO0O0o000OO0O000oo0o()',
    'public float O0o0OoOOooOo0O0OOoo0Oo00()',
    'public float OoooO0OO0000O00oo0Oo00OO()',
    'public float oOOO00ooO0oOOoOOo0OoOOOo()'
)) {
    Assert-Contains $ysmBone $getter 'YSM arm bone metadata getter'
}

$ysmConfig = ((& $javap -p -classpath $ysm 'com.elfmcys.yesstevemodel.oOOoO0O0ooOo00O0o0OOOo0O') -join "`n") -replace '\s+', ' '
Assert-Contains $ysmConfig 'ModConfigSpec$BooleanValue OO000o0ooOooooOOOOO0Ooo0' 'YSM DisableSelfHands config option'
Assert-Contains $ysmConfig 'ModConfigSpec$BooleanValue Oo0O0OoOo0O0oOoo0000O0oO' 'YSM second RenderHandEvent guard config option'

$metadata = Get-Content -LiteralPath (Join-Path $project 'src\main\resources\META-INF\neoforge.mods.toml') -Raw
Assert-Contains $metadata 'version = "1.0.0"' 'delivery version 1.0.0'
Assert-Contains $metadata 'versionRange = "[21.1.0,21.2.0)"' 'NeoForge 21.1.x boundary'
Assert-Contains $metadata 'versionRange = "[1.21.1,1.21.2)"' 'Minecraft 1.21.1 boundary'
foreach ($range in @(
    'modId = "irons_artifice"',
    'versionRange = "[1.21.1-1.2.0,)"',
    'modId = "iaa_ysm_compat"',
    'versionRange = "[1.0.2,)"',
    'modId = "yes_steve_model"',
    'versionRange = "[2.6.5-neoforge+mc1.21.1]"',
    'modId = "geckolib"',
    'versionRange = "[4.9.6,5.0.0)"'
)) {
    Assert-Contains $metadata $range 'wide mod dependency range'
}

$mixinConfig = Get-Content -LiteralPath (Join-Path $project 'src\main\resources\iaa_ysm_arms.mixins.json') -Raw
Assert-Contains $mixinConfig 'com.dsh.iaaysmarms.mixin.IaaArmMixinPlugin' 'Mixin config plugin'
Assert-Contains $mixinConfig '"defaultRequire": 0' 'non-fatal injection fallback'

$enLang = Get-Content -LiteralPath (Join-Path $project 'src\main\resources\assets\iaa_ysm_arms\lang\en_us.json') -Raw
$zhLang = Get-Content -LiteralPath (Join-Path $project 'src\main\resources\assets\iaa_ysm_arms\lang\zh_cn.json') -Raw
Assert-Contains $enLang 'iaa_ysm_arms.configuration.useYsmArms.tooltip' 'English config-screen tooltip'
Assert-Contains $zhLang 'iaa_ysm_arms.configuration.useYsmArms' 'Chinese config-screen label'

$modClass = ((& $javap -c -p -classpath $jarPath 'com.dsh.iaaysmarms.IaaYsmArms') -join "`n")
Assert-Contains $modClass 'ModConfig$Type.CLIENT' 'client config registration'
Assert-Contains $modClass 'IConfigScreenFactory' 'NeoForge config-screen extension point'
Assert-Contains $modClass 'ConfigurationScreen' 'NeoForge built-in config screen'

$armBridge = ((& $javap -c -p -classpath $jarPath 'com.dsh.iaaysmarms.YsmArmBridge') -join "`n")
Assert-Contains $armBridge 'ArmConfig.useYsmArms:()Z' 'toggle read every frame'
Assert-Contains $armBridge 'YsmModelGeometry.fromCurrentModel' 'arm.json bounds adaptation'
Assert-Contains $armBridge 'BoundsVertexConsumer' 'YSM native arm mesh measurement fallback'

$armRenderer = ((& $javap -c -p -classpath $jarPath 'com.dsh.iaaysmarms.YsmArmRenderer') -join "`n")
Assert-Contains $armRenderer 'ArmPlacement.translationX' 'manual-offset-free inner-edge placement'

# This script only reads these files. A guard confirms that the pack has not been changed by this workspace.
$packCompatConfig = Get-Content -LiteralPath (Join-Path $PackRoot 'config\iaa_ysm_compat-client.toml') -Raw
if ($packCompatConfig -notmatch 'hideYsmFirstPersonHands\s*=\s*true') {
    throw 'Unexpected pack config state: hideYsmFirstPersonHands is no longer true'
}
$installed = @(Get-ChildItem -LiteralPath $mods -File -Filter '*iaa_ysm_arms*')
$builtHash = (Get-FileHash -LiteralPath $jarPath -Algorithm SHA256).Hash
foreach ($installedJar in $installed) {
    $installedHash = (Get-FileHash -LiteralPath $installedJar.FullName -Algorithm SHA256).Hash
    if ($installedHash -ne $builtHash) {
        throw "Installed add-on does not match the freshly built JAR: $($installedJar.Name)"
    }
}

Write-Output 'Target contract: PASS'
Write-Output 'Built JAR contents: PASS'
if ($installed.Count -eq 0) {
    Write-Output 'Pack state: original compat config untouched; add-on not currently installed'
} else {
    Write-Output 'Pack state: original compat config untouched; installed add-on matches built JAR'
}
Get-FileHash -LiteralPath $jarPath -Algorithm SHA256 | Select-Object Hash, Path
