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
