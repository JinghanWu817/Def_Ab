# Definitorial Abduction

[English](README.md) | **简体中文**

给定背景本体 O、观测 Φ 和需要遗忘的概念集合 F，工具计算一对 OWL 本体 ⟨H, X⟩。H 是解释观测的假设，其中不含 F 中的概念。X 包含约束新概念的公理，可以引用 F 中的概念。

实现参考 *Whereof One Cannot Explain, Thereof One Must Invent: Definitorial Abduction in ALCI via Strong Forgetting* 的图 1 和 Algorithm 1。命令行调用 Java API 的 explain 方法。

## 对照运行两个示例

需要 JDK 17 或更高版本和 Maven（本库已在 JDK 23.0.1、Maven 3.9.11 上验证）。首次构建由 Maven 下载依赖。在包含本 README 和 `pom.xml` 的目录运行以下命令。

```sh
mvn clean package
```

### 子类链（X = ∅）

[背景本体](examples/subclass-chain/background.owl) 给出 `A ⊑ B`，[观测文件](examples/subclass-chain/observation.owl) 给出 `D ⊑ B`。运行下面的命令，从 H 中排除 B。

```sh
java -jar target/definitorial-abduction-cli.jar \
  --kb examples/subclass-chain/background.owl \
  --observation examples/subclass-chain/observation.owl \
  --forget 'https://example.org/vocab#B' \
  --out results/subclass-chain
```

预期输出见 [hypothesis.owl](examples/subclass-chain/expected/hypothesis.owl) 和 [extension.owl](examples/subclass-chain/expected/extension.owl)。对照时请查看文件中的逻辑公理。文件头里的本体 IRI 由工具生成，每次运行可能不同。

打开 `results/subclass-chain/hypothesis.owl` 可以看到 **D ⊑ A**。结合背景公理即可得到 D ⊑ A ⊑ B，从而推出观测。解释只用到了已有概念，因此同目录的 `extension.owl` 含 0 条逻辑公理。

### 论文 Example 1（X ≠ ∅）

这个例子的 H 引入了新概念 U。运行后，可以对照两个结果目录的 `extension.owl`，看 U 如何通过公理与原本体联系起来。

```sh
java -jar target/definitorial-abduction-cli.jar \
  --kb examples/influenza/background.owl \
  --observation examples/influenza/observation.owl \
  --forget 'urn:example:influenza#Influenza' \
  --out results/influenza
```

预期输出见 [hypothesis.owl](examples/influenza/expected/hypothesis.owl) 和 [extension.owl](examples/influenza/expected/extension.owl)。

成功时会打印 `EXPLAINED  H = 1 axioms, X = 3 axioms`。在 Protégé 等 OWL 工具中打开结果目录的两个文件即可查看公理。以下用 U 表示工具生成的新概念。

| 文件 | Example 1 的逻辑内容 |
| --- | --- |
| `hypothesis.owl` | DeadYoungAdults ⊑ ∀diagWith.U |
| `extension.owl` | U ⊑ Influenza；ReturnSoldiers ⊑ ∃diagWith.U；U ⊑ ∃diagWith⁻.ReturnSoldiers |

若要在推理器中单独检查这个结果，载入 O、H 和 X，查询是否蕴含 Φ。工具在写文件前也会用 HermiT 检查 O ∪ X ∪ H 的一致性及其对 Φ 中每条逻辑公理的蕴含。

## 换成自己的本体

| 参数 | 含义 |
| --- | --- |
| `--kb FILE` | 背景本体 O 的 OWL 文件 |
| `--observation FILE` | 观测 Φ 的 OWL 文件，可以含多条公理 |
| `--forget IRI` | 从 H 中排除的概念的完整 IRI。每个概念使用一次此选项，省略表示 F 为空 |
| `--out DIR` | 本次结果的新目录。重复运行时另选目录，以保留已有结果 |
| `--help` | 查看命令格式 |

输入范围是论文中的 **ALCI TBox**。概念支持 ⊤、⊥、否定、交、并、存在和全称限制，角色支持命名对象属性及其逆。工具接受子类公理，也会将等价类、互斥类、对象属性定义域和值域展开为 GCI。处理范围包括 OWL imports 闭包。声明和注解不参与推理。遇到 ABox 断言、角色层级、基数限制等范围外的逻辑输入时，工具会报告出错的公理或表达式。

遗忘对象是 O 或 Φ 的逻辑公理中出现的命名概念。不同命名空间中短名相同的概念会按各自的 IRI 处理。命名概念之间的子类公理若连成环，环上的概念等价。例如，已知 `A ⊑ B` 和 `B ⊑ A`，从观测 `D ⊑ B` 中遗忘 `B`，可得 `H = {D ⊑ A}`、`X = ∅`。工具优先使用可保留的等价名。如果所有等价名都要遗忘，就在需要时继续消去其代表。其他含环输入也可能得到解释。工具按技术附录 G 在消元时逐条检查当前背景子句，包括先前消元产生的子句，并在完整背景上验证结果。

如果 Φ 已经不含 F 中的概念，工具在输入检查后可直接返回 H = Φ、X = ∅。消元时会先提取公共合取项，再按需展开 CNF。H 中互相独立的布尔分支可以保留紧凑形式。需要完整分配的背景子句仍可能指数增长。

### 运行状态

| 状态 | 含义 |
| --- | --- |
| `EXPLAINED` | 已通过一致性、观测蕴含和遗忘签名检查，输出 H 和 X |
| `ALREADY_ENTAILED` | O 已经蕴含 Φ |
| `INCONSISTENT_BACKGROUND` | O 本身不一致 |
| `INCONSISTENT_OBSERVATION` | O 与 Φ 联合不一致 |
| `CYCLIC` | 归约时，同一条当前背景子句中既有待消元概念的正出现，也有其负出现，或消元再次遇到已消去的概念。此状态描述本次消元过程。 |
| `INCONSISTENT_EXPLANATION` | 生成的 H、X 与 O 联合不一致；可能存在其他解释 |
| `VERIFICATION_FAILED` | 候选结果未通过签名或蕴含检查 |

成功导出时退出码为 0。返回上表中其他推理状态时退出码为 1。参数、文件、片段或运行错误的退出码为 2。只有成功时才生成结果目录。验证覆盖当前实例的一致性和蕴含；保守扩展与最优性的理论条件见论文及技术补充。

## 在 Java 中调用

运行 `mvn install` 可将普通库 JAR 安装到本地 Maven 仓库，坐标为 `org.definitorial:definitorial-abduction:1.0-SNAPSHOT`。以下代码可放入声明了 `throws OWLOntologyCreationException` 的方法，使用 OWL API 的 `OWLManager`、`IRI` 和工具的 `org.definitorial.abduction.DefinitorialAbduction`。

```java
var kb = OWLManager.createOWLOntologyManager()
        .loadOntologyFromOntologyDocument(new java.io.File("examples/influenza/background.owl"));
var observation = OWLManager.createOWLOntologyManager()
        .loadOntologyFromOntologyDocument(new java.io.File("examples/influenza/observation.owl"));
var result = DefinitorialAbduction.explain(kb, observation,
        java.util.Set.of(IRI.create("urn:example:influenza#Influenza")));
if (result.status() == DefinitorialAbduction.Status.EXPLAINED) {
    java.util.Set<org.semanticweb.owlapi.model.OWLAxiom> h = result.hypothesis();
    java.util.Set<org.semanticweb.owlapi.model.OWLAxiom> x = result.extension();
}
```

如需检查输入预检通过后生成的原始候选，可用相同参数调用 `DefinitorialAbduction.candidate(...)`。生成的候选标记为 `UNVERIFIED`，尚未清理必空见证或执行最终验证。命令行仍使用 `explain(...)`。

## 从论文定位到代码

| 论文或使用环节 | 代码 |
| --- | --- |
| 输入 OWL、公理展开、IRI 与结果转换 | [OwlCodec.java](src/main/java/org/definitorial/abduction/OwlCodec.java) |
| 子句化与化简 | [Clauses.java](src/main/java/org/definitorial/abduction/Clauses.java)、[SimplifierALCOI.java](src/main/java/org/definitorial/abduction/SimplifierALCOI.java) |
| A-reduced form、临时 definer 和附录 G 的运行时循环检查 | [DefinerReduction.java](src/main/java/org/definitorial/abduction/DefinerReduction.java) |
| 图 1 的 ∀/∃-surfacing 和见证公理 | [Surfacing.java](src/main/java/org/definitorial/abduction/Surfacing.java) |
| Algorithm 1 的 Ackermann 消元、按极性替换、收集 X | [Calculus.java](src/main/java/org/definitorial/abduction/Calculus.java) |
| 公共 API、推理前置检查和最终验证 | [DefinitorialAbduction.java](src/main/java/org/definitorial/abduction/DefinitorialAbduction.java) |
| 命令行、示例与语义回归测试 | [Main.java](src/main/java/org/definitorial/abduction/Main.java)、[Example 1](examples/influenza)、[AbductionTest.java](src/test/java/org/definitorial/abduction/AbductionTest.java) |
