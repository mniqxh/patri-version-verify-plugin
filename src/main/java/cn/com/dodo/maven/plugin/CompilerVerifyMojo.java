package cn.com.dodo.maven.plugin;

import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Properties;


@Mojo(
        name = "compilerVerify",
        defaultPhase = LifecyclePhase.COMPILE,
        requiresDependencyResolution = ResolutionScope.COMPILE)
public class CompilerVerifyMojo extends AbstractMojo {
    @Parameter(property = "compilerVerify.varParentGroupId")
    private String varParentGroupId;
    @Parameter(property = "compilerVerify.varParentArtifactId")
    private String varParentArtifactId;
    @Parameter(property = "compilerVerify.varStrict", defaultValue = "false")
    private Boolean varStrict;
    @Parameter(defaultValue = "${project}", required = true, readonly = true)
    private MavenProject project;

    @Override
    public void execute() throws MojoExecutionException {
        getLog().info("compilerVerify start----------------------------------------");
        if (project.getParent() == null) {
            getLog().info("pom no parent compilerVerify ignore");
            return;
        }
        getLog().info("var:parentGroupId,parentArtifactId " + varParentGroupId + " " + varParentArtifactId);

        String projectParentGroupId = project.getParent().getGroupId();
        String projectParentArtifactId = project.getParent().getArtifactId();
        getLog().info("maven:projectParentGroupId,projectParentArtifactId " + projectParentGroupId + " " + projectParentArtifactId);
        if (!Objects.equals(projectParentGroupId, varParentGroupId)
                || !Objects.equals(projectParentArtifactId, varParentArtifactId)) {
            getLog().info("compilerVerify: parentGroupId or parentArtifactId is not equal ignore");
            return;
        }
        // 获取当前pom依赖列表
        List<Dependency> dependencyList = fetchDependencyList();
        if (null == dependencyList || dependencyList.size() == 0) {
            getLog().info("pom no dependency compilerVerify ignore");
            return;
        }
        // 获取父级pom的
        List<Properties> parentPropertiesList = fetchParentPropertiesList(project);
        // 过滤非空版本（开启严格模式，父pom定义版本引用也报错）
        List<Dependency> filterDependencyList = filterDependencyList(dependencyList, parentPropertiesList);
        if (filterDependencyList != null && filterDependencyList.size() > 0) {
            StringBuffer errorMessage = new StringBuffer();
            errorMessage.append("项目版本号检查模式：").append(varStrict ? "严格模式" : "非严格模式").append("\n");
            errorMessage.append("当前项目存在以下依赖定义了版本号，请检查：").append("\n");
            for (Dependency dependency : filterDependencyList) {
                errorMessage.append(dependency.getGroupId()).append(" ").append(dependency.getArtifactId()).append(" ").append(dependency.getVersion()).append("\n");
            }
            getLog().error(errorMessage);
            throw new MojoExecutionException("项目版本号检查模式：" + (varStrict ? "严格模式" : "非严格模式") + "，存在依赖定义了版本号，请检查！");
        }

        getLog().info("compilerVerify end----------------------------------------");
    }

    private List<Dependency> fetchDependencyList() {
        try {
            File pomFile = project.getFile();
            String pomPath = pomFile.getParent() + File.separator + "pom.xml";
            getLog().info("compilerVerify:pomFile " + pomPath);
            MavenXpp3Reader reader = new MavenXpp3Reader();
            Model model = reader.read(new FileInputStream(pomPath));
            List<Dependency> dependencyList = model.getDependencies();
            return dependencyList;
        } catch (Exception e) {
            getLog().error("Error reading pom.xml file: " + e.getMessage(), e);
        }
        return null;
    }

    private List<Properties> fetchParentPropertiesList(MavenProject project) {
        List<Properties> parentPropertiesList = new ArrayList<>();
        fetchParentPropertiesList(parentPropertiesList, project);
        return parentPropertiesList;
    }

    private void fetchParentPropertiesList(List<Properties> parentPropertiesList, MavenProject project) {
        if (null == project) {
            return;
        }
        if (project.getParent() != null) {
            Properties properties = project.getParent().getProperties();
            if (properties != null) {
                parentPropertiesList.add(properties);
            }
            fetchParentPropertiesList(parentPropertiesList, project.getParent());
        }
    }

    private List<Dependency> filterDependencyList(List<Dependency> dependencyList, List<Properties> parentPropertiesList) {
        List<Dependency> filterDependencyList = new ArrayList<>();
        for (Dependency dependency : dependencyList) {
            if (dependency.getVersion() != null) {
                if (varStrict) {
                    filterDependencyList.add(dependency);
                } else {
                    String version = dependency.getVersion();
                    if (version.startsWith("${")) {
                        String propertyKey = version.replace("${", "").replace("}", "");
                        String parentVersion = fetchVersionFromParent(parentPropertiesList, propertyKey);
                        if (null == parentVersion) {
                            filterDependencyList.add(dependency);
                        }
                    } else {
                        filterDependencyList.add(dependency);
                    }
                }
            }
        }
        return filterDependencyList;
    }

    private String fetchVersionFromParent(List<Properties> parentPropertiesList, String propertyKey) {
        for (Properties properties : parentPropertiesList) {
            String version = properties.getProperty(propertyKey);
            if (version != null) {
                return version;
            }
        }
        return null;
    }

} 