const { withProjectBuildGradle } = require('@expo/config-plugins');

const withMetaSDKRepo = (config) => {
  return withProjectBuildGradle(config, (config) => {
    let contents = config.modResults.contents;

    if (contents.includes('maven.pkg.github.com/facebook/meta-wearables')) {
      return config;
    }

    const metaRepo = `
        maven {
            url "https://maven.pkg.github.com/facebook/meta-wearables-dat-android"
            credentials {
                username = project.findProperty("gpr.user") ?: System.getenv("GITHUB_USERNAME") ?: ""
                password = project.findProperty("gpr.key") ?: System.getenv("GITHUB_TOKEN") ?: ""
            }
        }`;

    const allProjectsReposRegex = /(allprojects\s*\{[\s\S]*?repositories\s*\{)/;
    if (allProjectsReposRegex.test(contents)) {
      contents = contents.replace(allProjectsReposRegex, `$1${metaRepo}`);
    } else {
      contents += `
allprojects {
    repositories {${metaRepo}
    }
}
`;
    }

    config.modResults.contents = contents;
    return config;
  });
};

module.exports = withMetaSDKRepo;
