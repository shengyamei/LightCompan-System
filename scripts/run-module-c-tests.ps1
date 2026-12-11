# 模块C 单元测试运行脚本（run-module-c-tests v1.1）
# 运行 8 个测试类，共 83 个用例（红牌 v2.0 18 条/叠加判定/误报、过滤、脱敏、LLM 网关、情绪校准、偏好、关联、安全底座）
# 变更：v1.1 并入成员D 内容安全规则后用例由 67 扩至 83（RedFlagRuleEngineTest 33、SafetyServiceTest 6 等）
# 用法：powershell -ExecutionPolicy Bypass -File scripts/run-module-c-tests.ps1
Set-Location -Path (Split-Path -Parent $PSScriptRoot)
$tests = "RedFlagRuleEngineTest,OutputFilterTest,PromptGuardTest,LlmServiceTest,MoodCalibrationServiceTest,PreferenceServiceTest,AssociationServiceTest,SafetyServiceTest"
& .\mvnw.cmd test "-Dtest=$tests" "-Dsurefire.failIfNoSpecifiedTests=false"
exit $LASTEXITCODE
