# 更新候補の判断 2026-12-24

公開メタデータ上の最新安定版との差分を記録する。互換性を確認して採用した版は解決済みグラフに反映済みである。

| 選択済み座標 | 最新安定版の索引 | 判断 |
|---|---|---|
| `com.android.tools.build.jetifier:jetifier-core:1.0.0-beta10` | `0.0.1` | AGPのJetifierが指定する版を維持。1.0系の安定版は索引にない。 |
| `com.android.tools.build.jetifier:jetifier-processor:1.0.0-beta10` | `0.0.1` | AGPのJetifierが指定する版を維持。1.0系の安定版は索引にない。 |
| `com.google.flatbuffers:flatbuffers-java:1.12.0` | `25.2.10` | AGPが使用するTensorFlowメタデータ関連の組み合わせを維持。生成コードとAPIの互換性確認が必要。 |
| `com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava` | `1.0` | Guava競合回避用の空モジュールを維持。 |
| `com.sun.istack:istack-commons-runtime:3.0.8` | `4.2.1` | AGPのJAXB関連構成に属する。メジャー版や名前空間の移行は親ツールとの互換性確認を待つ。 |
| `com.sun.xml.fastinfoset:FastInfoset:1.2.16` | `2.1.2` | AGPのJAXB関連構成に属する。メジャー版や名前空間の移行は親ツールとの互換性確認を待つ。 |
| `jakarta.activation:jakarta.activation-api:1.2.1` | `2.1.4` | AGPのJAXB関連構成に属する。メジャー版や名前空間の移行は親ツールとの互換性確認を待つ。 |
| `jakarta.inject:jakarta.inject-api:2.0.1` | `2.0.1.MR` | Daggerが指定するAPI版を維持。維持版とMR版の組み合わせは未検証。 |
| `jakarta.xml.bind:jakarta.xml.bind-api:2.3.2` | `4.0.6` | AGPのJAXB関連構成に属する。メジャー版や名前空間の移行は親ツールとの互換性確認を待つ。 |
| `net.sf.jopt-simple:jopt-simple:4.9` | `5.0.4` | AGP内部のメジャー更新に当たるため、親ツールの指定を維持。 |
| `net.sf.kxml:kxml2:2.3.0` | `2.2.2` | 選択済み版より公開索引が古いため維持。 |
| `org.checkerframework:checker-qual:2.5.8` | `4.5.0` | AGPが使用するTensorFlowメタデータ関連の組み合わせを維持。生成コードとAPIの互換性確認が必要。 |
| `org.glassfish.jaxb:jaxb-runtime:2.3.2` | `4.0.10` | AGPのJAXB関連構成に属する。メジャー版や名前空間の移行は親ツールとの互換性確認を待つ。 |
| `org.glassfish.jaxb:txw2:2.3.2` | `4.0.10` | AGPのJAXB関連構成に属する。メジャー版や名前空間の移行は親ツールとの互換性確認を待つ。 |
| `org.jetbrains.kotlin:fus-statistics-gradle-plugin:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-build-statistics:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-build-tools-api:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-build-tools-compat:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-build-tools-cri-impl:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-build-tools-impl:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-compiler-embeddable:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-compiler-runner:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-daemon-client:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-daemon-embeddable:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-gradle-plugin-annotations:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-gradle-plugin-api:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-gradle-plugin-idea-proto:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-gradle-plugin-idea:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-gradle-plugins-bom:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-klib-commonizer-api:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-native-utils:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-reflect:1.6.10` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-reflect:2.2.10` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-script-runtime:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-stdlib-jdk7:2.2.10` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.2.10` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-stdlib:2.4.10` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-stdlib:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-tooling-core:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-util-io:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-util-klib-metadata:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlin:kotlin-util-klib:2.4.21` | `2.5.0` | Kotlin 2.5.0はCodeQL 2.27.7で拒否されたため、コンパイラと関連ツールの版を維持。 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.8.0` | `1.11.0` | Kotlinコンパイラの独立した構成が使用。アプリ側は1.11.0に整合済み。 |
| `org.jetbrains:annotations:13.0` | `26.1.0` | Kotlinの独立したコンパイラ構成が使用。ビルドスクリプト側は26.1.0に整合済み。 |
| `org.jetbrains:annotations:23.0.0` | `26.1.0` | Kotlinの独立したコンパイラ構成が使用。ビルドスクリプト側は26.1.0に整合済み。 |
| `org.jvnet.staxex:stax-ex:1.8.1` | `2.1.0` | AGPのJAXB関連構成に属する。メジャー版や名前空間の移行は親ツールとの互換性確認を待つ。 |
| `org.tensorflow:tensorflow-lite-metadata:0.2.0` | `0.5.0` | AGPが使用するTensorFlowメタデータ関連の組み合わせを維持。生成コードとAPIの互換性確認が必要。 |

## 保留解除条件

以下は上表の全48件に適用する。単に最新版が公開されたことだけでは解除しない。

| 対象 | 互換性制約 | 解除条件 |
|---|---|---|
| Kotlinコンパイラ・Gradleプラグイン・関連ランタイム | CodeQL 2.27.7の抽出器がKotlin 2.5.0を拒否。独立構成のreflect、stdlibも親ツールに従う | CodeQLが対象Kotlin版を正式にサポートし、AGPとの組み合わせでコンパイル、単体テスト、lint、APK生成、CodeQL抽出が成功すること |
| コンパイラ専用coroutines・annotations | 独立したコンパイラ構成の依存。アプリやビルドスクリプトの制約を強制しない | 親Kotlinツールの依存更新、または独立構成での互換性検証成功 |
| JAXB・Activation・FastInfoset・istack・stax-ex・txw2 | javax/jakarta名前空間と関連APIの世代整合性 | AGPが新世代を採用するか、関連モジュール一式のAPI・リソース処理・ビルド回帰検証が成功すること |
| FlatBuffers・TensorFlow Lite Metadata・Checker Qual | AGP内部の生成コード・メタデータ処理との整合性 | 親ツールの更新、または生成コード/API互換性とAGPの関連処理を検証できること |
| jopt-simple | AGP内部のメジャー版変更 | 親ツールの更新、またはCLI/API互換性とビルド回帰検証成功 |
| Jakarta Inject | Daggerが選択するAPIとMR版の互換性 | Daggerの採用版変更、またはMR版の内容と生成コードの互換性確認およびビルド成功 |
| Jetifier core/processor | AGP指定のbeta10。古い安定版への降格は禁止 | AGPが互換性のある正式版を採用、またはJetifier依存を不要とする構成へ移行できること |
| Guava listenablefuture | 9999.0は意図的な空モジュール | Guavaの競合回避方式が変更され、重複クラスが発生しないことを確認できる場合のみ変更 |
| kxml2 | 公開索引が選択済み版より古い | 正規配布元で現行版以上の互換性のある正式版を確認できること |

再評価時はGoogle Maven/Maven Centralの公開メタデータと親ツールのリリース情報を照合し、解決済みグラフを再取得する。Android 8以降の互換性、署名設定、既存機能を維持し、必要なCI・CodeQLを通過した変更のみ採用する。未検証の候補は互換性確認済みとは扱わない。
