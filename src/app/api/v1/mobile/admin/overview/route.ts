import { getNairobiDate } from "@/lib/antiSpam";
import { getAdminDashboardOverview, getAllMeetings } from "@/lib/dataStore";
import { verifyMobileBearerSession } from "@/lib/mobileAuth";
import { getRecentAttendanceForMobile } from "@/lib/mobileDataStore";
import {
  getNairobiClockTime,
  toMobileMeetingDto,
  type MobileOverviewDto,
} from "@/lib/mobileDto";
import { mobileError, mobileOk } from "@/lib/mobileResponses";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const auth = await verifyMobileBearerSession(request);
  if (!auth.ok) return auth.response;

  try {
    const [overview, meetings, recentAttendance] = await Promise.all([
      getAdminDashboardOverview(),
      getAllMeetings(),
      getRecentAttendanceForMobile(10),
    ]);

    const todayNairobi = getNairobiDate();
    const timeNairobi = getNairobiClockTime();
    const meetingDtos = meetings.map((m) =>
      toMobileMeetingDto(m, todayNairobi, timeNairobi)
    );

    const activeRollCallMeetings = meetingDtos.filter(
      (m) =>
        m.sessionDate === todayNairobi &&
        m.status === "Open" &&
        timeNairobi >= m.opensAt &&
        timeNairobi < m.closesAt
    );

    const upcomingMeetings = meetingDtos
      .filter((m) => m.sessionDate >= todayNairobi && m.status !== "Closed")
      .sort((a, b) => a.sessionDate.localeCompare(b.sessionDate))
      .slice(0, 6);

    const payload: MobileOverviewDto = {
      stats: overview.stats,
      activeRollCallMeetings,
      upcomingMeetings,
      recentAttendance,
      recentActivity: overview.recentActivity,
      sheetsSync: overview.sheetsSync,
    };

    return mobileOk(payload);
  } catch {
    return mobileError(
      "SERVICE_UNAVAILABLE",
      "Could not load dashboard overview.",
      503
    );
  }
}
