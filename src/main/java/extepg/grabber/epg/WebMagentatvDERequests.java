package extepg.grabber.epg;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public class WebMagentatvDERequests {
    private static final DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyyMMdd000000");

    private static final String AUTHENTICATE =
            """
                        {
                             "areaid":"1",
                             "cnonce":"28a5e69092245cdf503dc3cb901ad532",
                             "mac":"1b645d1c-97af-4c4b-aa5c-964afaaf7e5a",
                             "preSharedKeyID":"NGTV000001",
                             "subnetId":"4901",
                             "templatename":"NGTV",
                             "terminalid":"1b645d1c-97af-4c4b-aa5c-964afaaf7e5a",
                             "terminaltype":"WEB-MTV",
                             "terminalvendor":"WebTV",
                             "timezone":"Europe/Berlin",
                             "usergroup":"-1",
                             "userType":3
                             ,"utcEnable":1
                        }
                    """;

    private static final String CHANNELS =
            """
                        {
                          "channelNamespace": 2,
                          "filterlist": [
                            {
                              "key": "IsHide",
                              "value": "-1"
                            }
                          ],
                          "metaDataVer": "Channel/1.1",
                          "properties": [
                            {
                              "include": "/channellist/logicalChannel/contentId,/channellist/logicalChannel/name",
                              "name": "logicalChannel"
                            }
                          ],
                          "returnSatChannel": 0
                        }
                    """;

    private static final String EPG =
            """
                        {
                        "count": -1,
                        "isFillProgram": 1,
                        "offset": 0,
                        "properties": [
                          {
                            "include":
                              "endtime,externalContentCode,genres,id,name,starttime,channelid,pictures,producedate,ratingid,introduce,seriesID,audioAttribute,cast,country,episodeInformation,lifetimeId,ratingForeignsn,seasonNum,subName,subNum,type,videoAttribute",
                            "name": "playbill"
                          }
                        ],
                        "type": 2,
                        "begintime": "%s",
                        "channelid": "%s",
                        "endtime": "%s"
                      }
                    """;

    public static String getAuthenticate() {
        return AUTHENTICATE;
    }

    public static String getChannels() {
        return CHANNELS;
    }

    public static String getEpg(LocalDate date, String siteId) {
        String beginTime = dateFormatter.format(date);
        String endTime = dateFormatter.format(date.plusDays(14));


        return String.format(EPG, beginTime, siteId, endTime);
    }
}
