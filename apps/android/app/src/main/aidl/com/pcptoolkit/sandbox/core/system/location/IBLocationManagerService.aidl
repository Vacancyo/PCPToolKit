// IFakeLocationManager.aidl
package com.pcptoolkit.sandbox.core.system.location;

import com.pcptoolkit.sandbox.entity.location.SandboxLocation;
import com.pcptoolkit.sandbox.entity.location.SandboxCell;

import java.util.List;


interface IBLocationManagerService {
    int getPattern(int userId, String pkg);

    void setPattern(int userId, String pkg, int mode);

    void setCell(int userId, String pkg,in  SandboxCell cell);

    void setAllCell(int userId, String pkg,in  List<SandboxCell> cell);

    void setNeighboringCell(int userId, String pkg,in  List<SandboxCell> cells);
    List<SandboxCell> getNeighboringCell(int userId, String pkg);

    void setGlobalCell(in SandboxCell cell);

    void setGlobalAllCell(in List<SandboxCell> cell);

    void setGlobalNeighboringCell(in List<SandboxCell> cell);

    List<SandboxCell> getGlobalNeighboringCell();

    SandboxCell getCell(int userId, String pkg);

    List<SandboxCell> getAllCell(int userId, String pkg);

    void setLocation(int userId, String pkg,in  SandboxLocation location);

    SandboxLocation getLocation(int userId, String pkg);

    void setGlobalLocation(in SandboxLocation location);

    SandboxLocation getGlobalLocation();

    void requestLocationUpdates(in IBinder listener, String packageName, int userId);

    void removeUpdates(in IBinder listener);
}