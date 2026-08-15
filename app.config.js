const metaAppId = process.env.EXPO_PUBLIC_META_APP_ID || '0';
const metaClientToken = process.env.EXPO_PUBLIC_META_CLIENT_TOKEN || '';

module.exports = {
  expo: {
    name: 'Glasses Companion',
    slug: 'meta-glasses-companion',
    version: '1.0.0',
    orientation: 'portrait',
    icon: './assets/images/icon.png',
    scheme: 'glassescompanion',
    userInterfaceStyle: 'dark',
    newArchEnabled: true,
    splash: {
      image: './assets/images/splash-icon.png',
      resizeMode: 'contain',
      backgroundColor: '#0A0A14',
    },
    ios: {
      supportsTablet: false,
      bundleIdentifier: 'com.smartglasses.companion',
      infoPlist: {
        UIBackgroundModes: [
          'bluetooth-peripheral',
          'external-accessory',
          'audio',
        ],
        UISupportedExternalAccessoryProtocols: [
          'com.meta.ar.wearable',
        ],
        LSApplicationQueriesSchemes: [
          'fb-viewapp',
        ],
        NSBluetoothAlwaysUsageDescription:
          'Needed to connect to your Meta smart glasses for voice communication with your AI agent.',
        NSMicrophoneUsageDescription:
          'Needed to capture your voice through the glasses microphone and send it to your AI agent.',
        MWDAT: {
          AppLinkURLScheme: 'glassescompanion://',
        },
      },
    },
    android: {
      package: 'com.smartglasses.companion',
      minSdkVersion: 31,
      adaptiveIcon: {
        backgroundColor: '#0A0A14',
        foregroundImage: './assets/images/android-icon-foreground.png',
        backgroundImage: './assets/images/android-icon-background.png',
        monochromeImage: './assets/images/android-icon-monochrome.png',
      },
      permissions: [
        'android.permission.BLUETOOTH',
        'android.permission.BLUETOOTH_CONNECT',
        'android.permission.BLUETOOTH_SCAN',
        'android.permission.RECORD_AUDIO',
        'android.permission.INTERNET',
      ],
    },
    web: {
      favicon: './assets/images/favicon.png',
    },
    plugins: [
      'expo-router',
      'expo-font',
      'expo-web-browser',
      'expo-dev-client',
      [
        'expo-meta-wearables',
        {
          appId: metaAppId,
          clientToken: metaClientToken,
          urlScheme: 'glassescompanion',
          analyticsOptOut: true,
        },
      ],
      './plugins/withMetaSDKRepo',
      './plugins/withDuplicateClassFix',
      './plugins/withMetaAppId',
      './plugins/withCleartextTraffic',
    ],
    experiments: {
      typedRoutes: true,
      reactCompiler: true,
    },
    extra: {
      metaCredentials: {
        appId: metaAppId,
        clientToken: metaClientToken,
        note: 'Set EXPO_PUBLIC_META_APP_ID and EXPO_PUBLIC_META_CLIENT_TOKEN from your own Wearables Developer Center project. Voice over Bluetooth works without these; camera does not.',
      },
    },
  },
};
