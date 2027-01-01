package com.pcptoolkit.sandbox.core.system.pm;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.util.ArrayMap;

import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

import com.pcptoolkit.sandbox.utils.Slog;



public class ComponentResolver {
    public static final String TAG = "ComponentResolver";

    private final Object lock = new Object();

    
    private final ActivityIntentResolver activities = new ActivityIntentResolver();

    
    private final ProviderIntentResolver providers = new ProviderIntentResolver();

    
    private final ActivityIntentResolver receivers = new ActivityIntentResolver();

    
    private final ServiceIntentResolver services = new ServiceIntentResolver();
    
    private final ArrayMap<String, SandboxPackage.Provider> providersByAuthority = new ArrayMap<>();

    public ComponentResolver() {
    }

    void addAllComponents(SandboxPackage pkg) {
        final ArrayList<SandboxPackage.ActivityIntentInfo> newIntents = new ArrayList<>();
        synchronized (lock) {
            addActivitiesLocked(pkg, newIntents);
            addServicesLocked(pkg);
            addProvidersLocked(pkg);
            addReceiversLocked(pkg);
        }
    }

    void removeAllComponents(SandboxPackage pkg) {
        synchronized (lock) {
            removeAllComponentsLocked(pkg);
        }
    }

    private void removeAllComponentsLocked(SandboxPackage pkg) {
        int componentSize;
        StringBuilder r;
        int i;

        componentSize = pkg.activities.size();
        r = null;
        for (i = 0; i < componentSize; i++) {
            SandboxPackage.Activity a = pkg.activities.get(i);
            activities.removeActivity(a, "activity");
        }
        componentSize = pkg.providers.size();
        r = null;
        for (i = 0; i < componentSize; i++) {
            SandboxPackage.Provider p = pkg.providers.get(i);
            providers.removeProvider(p);
            if (p.info.authority == null) {
                
                
                
                continue;
            }
            String[] names = p.info.authority.split(";");
            for (int j = 0; j < names.length; j++) {
                if (providersByAuthority.get(names[j]) == p) {
                    providersByAuthority.remove(names[j]);
                }
            }
            providersByAuthority.remove(p.info.authority);
        }

        final String removingPackage = pkg.applicationInfo != null ? pkg.applicationInfo.packageName : null;
        if (!TextUtils.isEmpty(removingPackage)) {
            for (int index = providersByAuthority.size() - 1; index >= 0; index--) {
                final SandboxPackage.Provider mappedProvider = providersByAuthority.valueAt(index);
                final ComponentName mappedComponent = (mappedProvider != null) ? mappedProvider.getComponentName() : null;
                if (mappedComponent != null && removingPackage.equals(mappedComponent.getPackageName())) {
                    providersByAuthority.removeAt(index);
                }
            }
        }

        componentSize = pkg.receivers.size();
        r = null;
        for (i = 0; i < componentSize; i++) {
            SandboxPackage.Activity a = pkg.receivers.get(i);
            receivers.removeActivity(a, "receiver");
        }

        componentSize = pkg.services.size();
        r = null;
        for (i = 0; i < componentSize; i++) {
            SandboxPackage.Service s = pkg.services.get(i);
            services.removeService(s);
        }
    }

    private void addActivitiesLocked(SandboxPackage pkg,
                                     List<SandboxPackage.ActivityIntentInfo> newIntents) {
        final int activitiesSize = pkg.activities.size();
        for (int i = 0; i < activitiesSize; i++) {
            SandboxPackage.Activity a = pkg.activities.get(i);
            a.info.processName =
                    SandboxPackageManagerService.fixProcessName(pkg.applicationInfo.processName, a.info.processName);
            activities.addActivity(a, "activity", newIntents);
        }
    }

    private void addProvidersLocked(SandboxPackage pkg) {
        final int providersSize = pkg.providers.size();
        for (int i = 0; i < providersSize; i++) {
            SandboxPackage.Provider p = pkg.providers.get(i);
            p.info.processName = SandboxPackageManagerService.fixProcessName(pkg.applicationInfo.processName,
                    p.info.processName);
            providers.addProvider(p);
            final String originalAuthority = p.info.authority;
            if (originalAuthority != null) {
                final String[] names = originalAuthority.split(";");
                String rebuiltAuthority = null;
                for (String name : names) {
                    if (TextUtils.isEmpty(name)) {
                        continue;
                    }
                    if (!providersByAuthority.containsKey(name)) {
                        providersByAuthority.put(name, p);
                        if (rebuiltAuthority == null) {
                            rebuiltAuthority = name;
                        } else {
                            rebuiltAuthority = rebuiltAuthority + ";" + name;
                        }
                    } else {
                        final SandboxPackage.Provider other = providersByAuthority.get(name);
                        final ComponentName component = (other != null && other.getComponentName() != null)
                                ? other.getComponentName() : null;
                        final String packageName = component != null ? component.getPackageName() : "?";
                        Slog.w(TAG, "Skipping provider name " + name
                                + " (in package " + pkg.applicationInfo.packageName + ")"
                                + ": name already used by " + packageName);
                    }
                }

                p.info.authority = (rebuiltAuthority != null) ? rebuiltAuthority : originalAuthority;
            }
        }
    }

    private void addReceiversLocked(SandboxPackage pkg) {
        final int receiversSize = pkg.receivers.size();
        for (int i = 0; i < receiversSize; i++) {
            SandboxPackage.Activity a = pkg.receivers.get(i);
            a.info.processName = SandboxPackageManagerService.fixProcessName(pkg.applicationInfo.processName,
                    a.info.processName);
            receivers.addActivity(a, "receiver", null);
        }
    }

    private void addServicesLocked(SandboxPackage pkg) {
        final int servicesSize = pkg.services.size();
        for (int i = 0; i < servicesSize; i++) {
            SandboxPackage.Service s = pkg.services.get(i);
            s.info.processName = SandboxPackageManagerService.fixProcessName(pkg.applicationInfo.processName,
                    s.info.processName);
            services.addService(s);
        }
    }


    
    SandboxPackage.Activity getActivity(ComponentName component) {
        synchronized (lock) {
            return activities.activities.get(component);
        }
    }

    
    SandboxPackage.Provider getProvider(ComponentName component) {
        synchronized (lock) {
            return providers.providers.get(component);
        }
    }

    
    SandboxPackage.Activity getReceiver(ComponentName component) {
        synchronized (lock) {
            return receivers.activities.get(component);
        }
    }

    
    SandboxPackage.Service getService(ComponentName component) {
        synchronized (lock) {
            return services.services.get(component);
        }
    }

    List<ResolveInfo> queryActivities(Intent intent, String resolvedType, int flags, int userId) {
        synchronized (lock) {
            return activities.queryIntent(intent, resolvedType, flags, userId);
        }
    }

    List<ResolveInfo> queryActivities(Intent intent, String resolvedType, int flags,
                                      List<SandboxPackage.Activity> activities, int userId) {
        synchronized (lock) {
            return this.activities.queryIntentForPackage(
                    intent, resolvedType, flags, activities, userId);
        }
    }

    List<ResolveInfo> queryProviders(Intent intent, String resolvedType, int flags, int userId) {
        synchronized (lock) {
            return providers.queryIntent(intent, resolvedType, flags, userId);
        }
    }

    List<ResolveInfo> queryProviders(Intent intent, String resolvedType, int flags,
                                     List<SandboxPackage.Provider> providers, int userId) {
        synchronized (lock) {
            return this.providers.queryIntentForPackage(intent, resolvedType, flags, providers, userId);
        }
    }

    List<ProviderInfo> queryProviders(String processName, String metaDataKey, int flags,
                                      int userId) {
        List<ProviderInfo> providerList = new ArrayList<>();
        synchronized (lock) {
            for (int i = providers.providers.size() - 1; i >= 0; --i) {
                final SandboxPackage.Provider p = providers.providers.valueAt(i);
                final SandboxPackageSettings ps = (SandboxPackageSettings) p.owner.extras;
                if (ps == null) {
                    continue;
                }
                if (p.info.authority == null) {
                    continue;
                }
                if (processName != null && (!p.info.processName.equals(processName))) {
                    continue;
                }
                
                if (metaDataKey != null
                        && (p.metaData == null || !p.metaData.containsKey(metaDataKey))) {
                    continue;
                }
                final ProviderInfo info = PackageManagerCompat.generateProviderInfo(p, flags, ps.readUserState(userId), userId);
                if (info == null) {
                    continue;
                }



                providerList.add(info);
            }
        }
        return providerList;
    }

    ProviderInfo queryProvider(String authority, int flags, int userId) {
        synchronized (lock) {
            final SandboxPackage.Provider p = providersByAuthority.get(authority);
            if (p == null) {
                return null;
            }
            SandboxPackageSettings ps = p.owner.extras;
            return PackageManagerCompat.generateProviderInfo(p, flags, ps.readUserState(userId), userId);
        }
    }

    List<ResolveInfo> queryReceivers(Intent intent, String resolvedType, int flags, int userId) {
        synchronized (lock) {
            return receivers.queryIntent(intent, resolvedType, flags, userId);
        }
    }

    List<ResolveInfo> queryReceivers(Intent intent, String resolvedType, int flags,
                                     List<SandboxPackage.Activity> receivers, int userId) {
        synchronized (lock) {
            return this.receivers.queryIntentForPackage(intent, resolvedType, flags, receivers, userId);
        }
    }

    List<ResolveInfo> queryServices(Intent intent, String resolvedType, int flags, int userId) {
        synchronized (lock) {
            return services.queryIntent(intent, resolvedType, flags, userId);
        }
    }

    List<ResolveInfo> queryServices(Intent intent, String resolvedType, int flags,
                                    List<SandboxPackage.Service> services, int userId) {
        synchronized (lock) {
            return this.services.queryIntentForPackage(intent, resolvedType, flags, services, userId);
        }
    }


    private static final class ServiceIntentResolver extends IntentResolver<SandboxPackage.ServiceIntentInfo, ResolveInfo> {

        @Override
        public List<ResolveInfo> queryIntent(Intent intent, String resolvedType,
                                             boolean defaultOnly, int userId) {
            flags = defaultOnly ? PackageManager.MATCH_DEFAULT_ONLY : 0;
            return super.queryIntent(intent, resolvedType, defaultOnly, userId);
        }

        List<ResolveInfo> queryIntent(Intent intent, String resolvedType, int flags,
                                      int userId) {
            this.flags = flags;
            return super.queryIntent(intent, resolvedType,
                    (flags & PackageManager.MATCH_DEFAULT_ONLY) != 0,
                    userId);
        }

        List<ResolveInfo> queryIntentForPackage(Intent intent, String resolvedType,
                                                int flags, List<SandboxPackage.Service> packageServices, int userId) {
            if (packageServices == null) {
                return null;
            }
            this.flags = flags;
            final boolean defaultOnly = (flags & PackageManager.MATCH_DEFAULT_ONLY) != 0;
            final int servicesSize = packageServices.size();
            ArrayList<SandboxPackage.ServiceIntentInfo[]> listCut = new ArrayList<>(servicesSize);

            ArrayList<SandboxPackage.ServiceIntentInfo> intentFilters;
            for (int i = 0; i < servicesSize; ++i) {
                intentFilters = packageServices.get(i).intents;
                if (intentFilters != null && intentFilters.size() > 0) {
                    SandboxPackage.ServiceIntentInfo[] array =
                            new SandboxPackage.ServiceIntentInfo[intentFilters.size()];
                    intentFilters.toArray(array);
                    listCut.add(array);
                }
            }
            return super.queryIntentFromList(intent, resolvedType, defaultOnly, listCut, userId);
        }

        void addService(SandboxPackage.Service s) {
            services.put(s.getComponentName(), s);
            final int intentsSize = s.intents.size();
            int j;
            for (j = 0; j < intentsSize; j++) {
                SandboxPackage.ServiceIntentInfo intent = s.intents.get(j);
                addFilter(intent);
            }
        }

        void removeService(SandboxPackage.Service s) {
            services.remove(s.getComponentName());
            final int intentsSize = s.intents.size();
            int j;
            for (j = 0; j < intentsSize; j++) {
                SandboxPackage.ServiceIntentInfo intent = s.intents.get(j);
                removeFilter(intent);
            }
        }

        @Override
        protected boolean isPackageForFilter(String packageName,
                                             SandboxPackage.ServiceIntentInfo info) {
            return packageName.equals(info.service.owner.packageName);
        }

        @Override
        protected SandboxPackage.ServiceIntentInfo[] newArray(int size) {
            return new SandboxPackage.ServiceIntentInfo[size];
        }

        @Override
        protected ResolveInfo newResult(SandboxPackage.ServiceIntentInfo filter, int match, int userId) {
            final SandboxPackage.ServiceIntentInfo info = (SandboxPackage.ServiceIntentInfo) filter;
            final SandboxPackage.Service service = info.service;
            SandboxPackageSettings ps = (SandboxPackageSettings) service.owner.extras;
            if (ps == null) {
                return null;
            }
            ServiceInfo si = PackageManagerCompat.generateServiceInfo(service, flags, ps.readUserState(userId), userId);

            final ResolveInfo res = new ResolveInfo();
            res.serviceInfo = si;
            if ((flags & PackageManager.GET_RESOLVED_FILTER) != 0) {
                res.filter = filter.intentFilter;
            }
            res.priority = info.intentFilter.getPriority();
            res.preferredOrder = service.owner.preferredOrder;
            res.match = match;
            res.isDefault = info.hasDefault;
            res.labelRes = info.labelRes;
            res.nonLocalizedLabel = info.nonLocalizedLabel;
            res.icon = info.icon;
            return res;
        }

        
        private final ArrayMap<ComponentName, SandboxPackage.Service> services = new ArrayMap<>();
        private int flags;
    }


    private static final class ActivityIntentResolver extends IntentResolver<SandboxPackage.ActivityIntentInfo, ResolveInfo> {

        @Override
        public List<ResolveInfo> queryIntent(Intent intent, String resolvedType,
                                             boolean defaultOnly, int userId) {
            flags = (defaultOnly ? PackageManager.MATCH_DEFAULT_ONLY : 0);
            return super.queryIntent(intent, resolvedType, defaultOnly, userId);
        }

        List<ResolveInfo> queryIntent(Intent intent, String resolvedType, int flags,
                                      int userId) {
            this.flags = flags;
            return super.queryIntent(intent, resolvedType,
                    (flags & PackageManager.MATCH_DEFAULT_ONLY) != 0,
                    userId);
        }

        List<ResolveInfo> queryIntentForPackage(Intent intent, String resolvedType,
                                                int flags, List<SandboxPackage.Activity> packageActivities, int userId) {
            if (packageActivities == null) {
                return null;
            }
            this.flags = flags;
            final boolean defaultOnly = (flags & PackageManager.MATCH_DEFAULT_ONLY) != 0;
            final int activitiesSize = packageActivities.size();
            ArrayList<SandboxPackage.ActivityIntentInfo[]> listCut = new ArrayList<>(activitiesSize);

            ArrayList<SandboxPackage.ActivityIntentInfo> intentFilters;
            for (int i = 0; i < activitiesSize; ++i) {
                intentFilters = packageActivities.get(i).intents;
                if (intentFilters != null && intentFilters.size() > 0) {
                    SandboxPackage.ActivityIntentInfo[] array =
                            new SandboxPackage.ActivityIntentInfo[intentFilters.size()];
                    intentFilters.toArray(array);
                    listCut.add(array);
                }
            }
            return super.queryIntentFromList(intent, resolvedType, defaultOnly, listCut, userId);
        }

        private void addActivity(SandboxPackage.Activity a, String type,
                                 List<SandboxPackage.ActivityIntentInfo> newIntents) {
            activities.put(a.getComponentName(), a);
            final int intentsSize = a.intents.size();
            for (int j = 0; j < intentsSize; j++) {
                SandboxPackage.ActivityIntentInfo intent = a.intents.get(j);
                if (newIntents != null && "activity".equals(type)) {
                    newIntents.add(intent);
                }
                addFilter(intent);
            }
        }

        private void removeActivity(SandboxPackage.Activity a, String type) {
            activities.remove(a.getComponentName());
            final int intentsSize = a.intents.size();
            for (int j = 0; j < intentsSize; j++) {
                SandboxPackage.ActivityIntentInfo intent = a.intents.get(j);
                removeFilter(intent);
            }
        }

        @Override
        protected boolean isPackageForFilter(String packageName,
                                             SandboxPackage.ActivityIntentInfo info) {
            return packageName.equals(info.activity.owner.packageName);
        }

        @Override
        protected SandboxPackage.ActivityIntentInfo[] newArray(int size) {
            return new SandboxPackage.ActivityIntentInfo[size];
        }

        @Override
        protected ResolveInfo newResult(SandboxPackage.ActivityIntentInfo info, int match, int userId) {
            final SandboxPackage.Activity activity = info.activity;
            SandboxPackageSettings ps = (SandboxPackageSettings) activity.owner.extras;
            if (ps == null) {
                return null;
            }
            ActivityInfo ai =
                    PackageManagerCompat.generateActivityInfo(activity, flags, ps.readUserState(userId), userId);
            if (ai == null) {
                return null;
            }

            final ResolveInfo res = new ResolveInfo();
            res.activityInfo = ai;
            if ((flags & PackageManager.GET_RESOLVED_FILTER) != 0) {
                res.filter = info.intentFilter;
            }
            res.priority = info.intentFilter.getPriority();
            res.preferredOrder = activity.owner.preferredOrder;
            
            
            res.match = match;
            res.isDefault = info.hasDefault;
            res.labelRes = info.labelRes;
            res.nonLocalizedLabel = info.nonLocalizedLabel;
            res.icon = info.icon;
            return res;
        }

        
        private final ArrayMap<ComponentName, SandboxPackage.Activity> activities =
                new ArrayMap<>();
        private int flags;
    }

    private static final class ProviderIntentResolver
            extends IntentResolver<SandboxPackage.ProviderIntentInfo, ResolveInfo> {
        @Override
        public List<ResolveInfo> queryIntent(Intent intent, String resolvedType,
                                             boolean defaultOnly, int userId) {
            flags = defaultOnly ? PackageManager.MATCH_DEFAULT_ONLY : 0;
            return super.queryIntent(intent, resolvedType, defaultOnly, userId);
        }

        List<ResolveInfo> queryIntent(Intent intent, String resolvedType, int flags,
                                      int userId) {
            this.flags = flags;
            return super.queryIntent(intent, resolvedType,
                    (flags & PackageManager.MATCH_DEFAULT_ONLY) != 0,
                    userId);
        }

        List<ResolveInfo> queryIntentForPackage(Intent intent, String resolvedType,
                                                int flags, List<SandboxPackage.Provider> packageProviders, int userId) {
            if (packageProviders == null) {
                return null;
            }
            this.flags = flags;
            final boolean defaultOnly = (flags & PackageManager.MATCH_DEFAULT_ONLY) != 0;
            final int providersSize = packageProviders.size();
            ArrayList<SandboxPackage.ProviderIntentInfo[]> listCut = new ArrayList<>(providersSize);

            ArrayList<SandboxPackage.ProviderIntentInfo> intentFilters;
            for (int i = 0; i < providersSize; ++i) {
                intentFilters = packageProviders.get(i).intents;
                if (intentFilters != null && intentFilters.size() > 0) {
                    SandboxPackage.ProviderIntentInfo[] array =
                            new SandboxPackage.ProviderIntentInfo[intentFilters.size()];
                    intentFilters.toArray(array);
                    listCut.add(array);
                }
            }
            return super.queryIntentFromList(intent, resolvedType, defaultOnly, listCut, userId);
        }

        void addProvider(SandboxPackage.Provider p) {
            providers.put(p.getComponentName(), p);
            final int intentsSize = p.intents.size();
            int j;
            for (j = 0; j < intentsSize; j++) {
                SandboxPackage.ProviderIntentInfo intent = p.intents.get(j);
                addFilter(intent);
            }
        }

        void removeProvider(SandboxPackage.Provider p) {
            providers.remove(p.getComponentName());
            final int intentsSize = p.intents.size();
            int j;
            for (j = 0; j < intentsSize; j++) {
                SandboxPackage.ProviderIntentInfo intent = p.intents.get(j);
                removeFilter(intent);
            }
        }

        @Override
        protected boolean allowFilterResult(
                SandboxPackage.ProviderIntentInfo filter, List<ResolveInfo> dest) {
            ProviderInfo filterPi = filter.provider.info;
            for (int i = dest.size() - 1; i >= 0; i--) {
                ProviderInfo destPi = dest.get(i).providerInfo;
                if (destPi.name.equals(filterPi.name)
                        && destPi.packageName.equals(filterPi.packageName)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        protected SandboxPackage.ProviderIntentInfo[] newArray(int size) {
            return new SandboxPackage.ProviderIntentInfo[size];
        }

        @Override
        protected boolean isPackageForFilter(String packageName,
                                             SandboxPackage.ProviderIntentInfo info) {
            return packageName.equals(info.provider.owner.packageName);
        }

        @Override
        protected ResolveInfo newResult(SandboxPackage.ProviderIntentInfo filter, int match, int userId) {
            final SandboxPackage.ProviderIntentInfo info = filter;
            final SandboxPackage.Provider provider = info.provider;
            SandboxPackageSettings ps = (SandboxPackageSettings) provider.owner.extras;
            if (ps == null) {
                return null;
            }

            ProviderInfo pi = PackageManagerCompat.generateProviderInfo(provider, flags, ps.readUserState(userId), userId);
            final ResolveInfo res = new ResolveInfo();
            res.providerInfo = pi;
            if ((flags & PackageManager.GET_RESOLVED_FILTER) != 0) {
                res.filter = filter.intentFilter;
            }
            res.priority = info.intentFilter.getPriority();
            res.preferredOrder = provider.owner.preferredOrder;
            res.match = match;
            res.isDefault = info.hasDefault;
            res.labelRes = info.labelRes;
            res.nonLocalizedLabel = info.nonLocalizedLabel;
            res.icon = info.icon;
            return res;
        }

        private final ArrayMap<ComponentName, SandboxPackage.Provider> providers = new ArrayMap<>();
        private int flags;
    }
}
