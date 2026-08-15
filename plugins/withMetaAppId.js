const { withAndroidManifest, AndroidConfig, withStringsXml } = require('@expo/config-plugins');

const SDK_APP_ID_KEY = 'com.meta.wearable.mwdat.APPLICATION_ID';
const SDK_CLIENT_TOKEN_KEY = 'com.meta.wearable.mwdat.CLIENT_TOKEN';
const LEGACY_APP_ID_KEY = 'com.meta.wearable.dat.APP_ID';
const LEGACY_CLIENT_TOKEN_KEY = 'com.meta.wearable.dat.CLIENT_TOKEN';
const APP_ID_STRING_RES = 'meta_wearable_app_id';
const CLIENT_TOKEN_STRING_RES = 'meta_wearable_client_token';

const withMetaAppId = (config) => {
  const appId =
    config?.extra?.metaCredentials?.appId ||
    findAppIdFromPlugins(config);
  const clientToken =
    config?.extra?.metaCredentials?.clientToken ||
    findClientTokenFromPlugins(config);

  if (!appId) return config;

  config = withStringsXml(config, (config) => {
    const strings = config.modResults.resources.string || [];

    upsertString(strings, APP_ID_STRING_RES, appId);
    if (clientToken) {
      upsertString(strings, CLIENT_TOKEN_STRING_RES, clientToken);
    }

    config.modResults.resources.string = strings;
    return config;
  });

  config = withAndroidManifest(config, (config) => {
    const mainApplication =
      AndroidConfig.Manifest.getMainApplicationOrThrow(config.modResults);
    const metaData = mainApplication['meta-data'] || [];

    const filtered = metaData.filter(
      (item) => {
        const name = item.$?.['android:name'];
        return name !== SDK_APP_ID_KEY &&
               name !== SDK_CLIENT_TOKEN_KEY &&
               name !== LEGACY_APP_ID_KEY &&
               name !== LEGACY_CLIENT_TOKEN_KEY;
      }
    );

    filtered.push({
      $: {
        'android:name': SDK_APP_ID_KEY,
        'android:value': `@string/${APP_ID_STRING_RES}`,
      },
    });

    if (clientToken) {
      filtered.push({
        $: {
          'android:name': SDK_CLIENT_TOKEN_KEY,
          'android:value': `@string/${CLIENT_TOKEN_STRING_RES}`,
        },
      });
    }

    mainApplication['meta-data'] = filtered;
    return config;
  });

  return config;
};

function upsertString(strings, name, value) {
  const idx = strings.findIndex((s) => s.$?.name === name);
  if (idx >= 0) {
    strings[idx]._ = value;
  } else {
    strings.push({
      $: { name, translatable: 'false' },
      _: value,
    });
  }
}

function findAppIdFromPlugins(config) {
  const plugins = config?.plugins || [];
  for (const plugin of plugins) {
    if (Array.isArray(plugin) && plugin[0] === 'expo-meta-wearables') {
      return plugin[1]?.appId;
    }
  }
  return null;
}

function findClientTokenFromPlugins(config) {
  const plugins = config?.plugins || [];
  for (const plugin of plugins) {
    if (Array.isArray(plugin) && plugin[0] === 'expo-meta-wearables') {
      return plugin[1]?.clientToken;
    }
  }
  return null;
}

module.exports = withMetaAppId;
