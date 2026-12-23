const MCC_MAP = {
  "93": 412,
  "355": 276,
  "213": 603,
  "1-684": 544,
  "376": 213,
  "244": 631,
  "1-264": 365,
  "1-268": 344,
  "54": 722,
  "374": 283,
  "297": 363,
  "61": 505,
  "43": 232,
  "994": 400,
  "1-242": 364,
  "973": 426,
  "880": 470,
  "1-246": 342,
  "375": 257,
  "32": 206,
  "501": 702,
  "229": 616,
  "1-441": 350,
  "975": 402,
  "591": 736,
  "387": 218,
  "267": 652,
  "55": 724,
  "1-284": 348,
  "673": 528,
  "359": 284,
  "226": 613,
  "257": 642,
  "855": 456,
  "237": 624,
  "238": 625,
  "1-345": 346,
  "236": 623,
  "235": 622,
  "56": 730,
  "86": 460,
  "57": 732,
  "269": 654,
  "682": 548,
  "506": 712,
  "385": 219,
  "53": 368,
  "357": 280,
  "420": 230,
  "243": 630,
  "45": 238,
  "253": 638,
  "1-767": 366,
  "1-809": 370,
  "1-849": 370,
  "1-829": 370,
  "593": 740,
  "20": 602,
  "503": 706,
  "240": 627,
  "291": 657,
  "372": 248,
  "251": 636,
  "500": 750,
  "298": 288,
  "679": 542,
  "358": 244,
  "33": 208,
  "689": 547,
  "241": 628,
  "220": 607,
  "995": 282,
  "49": 262,
  "233": 620,
  "350": 266,
  "30": 202,
  "299": 290,
  "1-473": 352,
  "590": 340,
  "1-671": 535,
  "502": 704,
  "224": 611,
  "245": 632,
  "592": 738,
  "509": 372,
  "504": 708,
  "852": 454,
  "36": 216,
  "354": 274,
  "91": 404,
  "62": 510,
  "98": 432,
  "964": 418,
  "353": 272,
  "972": 425,
  "39": 222,
  "225": 612,
  "1-876": 338,
  "1-658": 338,
  "81": 440,
  "962": 416,
  "7-7": 401,
  "7-6": 401,
  "254": 639,
  "686": 545,
  "383": 221,
  "965": 419,
  "996": 437,
  "856": 457,
  "371": 247,
  "961": 415,
  "266": 651,
  "231": 618,
  "218": 606,
  "423": 295,
  "370": 246,
  "352": 270,
  "853": 455,
  "389": 294,
  "261": 646,
  "265": 650,
  "60": 502,
  "960": 472,
  "223": 610,
  "356": 278,
  "692": 551,
  "596": 340,
  "222": 609,
  "230": 617,
  "52": 334,
  "691": 550,
  "373": 259,
  "377": 212,
  "976": 428,
  "382": 297,
  "1-664": 354,
  "212": 604,
  "258": 643,
  "95": 414,
  "264": 649,
  "674": 536,
  "977": 429,
  "31": 204,
  "687": 546,
  "64": 530,
  "505": 710,
  "227": 614,
  "234": 621,
  "683": 555,
  "850": 467,
  "1-670": 534,
  "47": 242,
  "968": 422,
  "92": 410,
  "680": 552,
  "970": 425,
  "507": 714,
  "675": 537,
  "595": 744,
  "51": 716,
  "63": 515,
  "48": 260,
  "351": 268,
  "1-787": 330,
  "1-939": 330,
  "974": 427,
  "242": 629,
  "262": 647,
  "40": 226,
  "7": 250,
  "250": 635,
  "290": 658,
  "1-869": 356,
  "1-758": 358,
  "508": 308,
  "1-784": 360,
  "685": 549,
  "378": 292,
  "239": 626,
  "966": 420,
  "221": 608,
  "381": 220,
  "248": 633,
  "232": 619,
  "65": 525,
  "1-721": 362,
  "421": 231,
  "386": 293,
  "677": 540,
  "252": 637,
  "27": 655,
  "82": 450,
  "211": 659,
  "34": 214,
  "94": 413,
  "249": 634,
  "597": 746,
  "268": 653,
  "46": 240,
  "41": 228,
  "963": 417,
  "886": 466,
  "992": 436,
  "255": 640,
  "66": 520,
  "670": 514,
  "228": 615,
  "690": 554,
  "676": 539,
  "1-868": 374,
  "216": 605,
  "90": 286,
  "993": 438,
  "1-649": 376,
  "688": 553,
  "1-340": 332,
  "256": 641,
  "380": 255,
  "971": 424,
  "44": 234,
  "1": 310,
  "598": 748,
  "998": 434,
  "678": 541,
  "379": 225,
  "58": 734,
  "84": 452,
  "681": 543,
  "967": 421,
  "260": 645,
  "263": 648,
  "599": 362
};

const CANADA_AREA_CODES = new Set([
  "204",
  "226",
  "236",
  "249",
  "250",
  "263",
  "289",
  "306",
  "343",
  "354",
  "365",
  "367",
  "368",
  "382",
  "403",
  "416",
  "418",
  "428",
  "431",
  "437",
  "438",
  "450",
  "468",
  "474",
  "506",
  "514",
  "519",
  "548",
  "579",
  "581",
  "584",
  "587",
  "604",
  "613",
  "639",
  "647",
  "672",
  "683",
  "705",
  "709",
  "742",
  "753",
  "778",
  "780",
  "782",
  "807",
  "819",
  "825",
  "867",
  "873",
  "902",
  "905"
]);

const COUNTRY_PROFILES = {
  "1": { iso: "US", lg: "en", mcc: "310", mnc: "260", name: "United States" },
  "1-CA": { iso: "CA", lg: "en", mcc: "302", mnc: "220", name: "Canada" },
  "1-787": { iso: "PR", lg: "es", mcc: "330", mnc: "110", name: "Puerto Rico" },
  "1-939": { iso: "PR", lg: "es", mcc: "330", mnc: "110", name: "Puerto Rico" },
  "1-809": { iso: "DO", lg: "es", mcc: "370", mnc: "001", name: "Dominican Republic" },
  "1-829": { iso: "DO", lg: "es", mcc: "370", mnc: "001", name: "Dominican Republic" },
  "1-849": { iso: "DO", lg: "es", mcc: "370", mnc: "001", name: "Dominican Republic" },
  "1-876": { iso: "JM", lg: "en", mcc: "338", mnc: "050", name: "Jamaica" },
  "1-658": { iso: "JM", lg: "en", mcc: "338", mnc: "050", name: "Jamaica" },
  "1-868": { iso: "TT", lg: "en", mcc: "374", mnc: "012", name: "Trinidad and Tobago" },
  "1-242": { iso: "BS", lg: "en", mcc: "364", mnc: "390", name: "Bahamas" },
  "1-246": { iso: "BB", lg: "en", mcc: "342", mnc: "600", name: "Barbados" },
  "7": { iso: "RU", lg: "ru", mcc: "250", mnc: "001", name: "Russia" },
  "7-KZ": { iso: "KZ", lg: "ru", mcc: "401", mnc: "002", name: "Kazakhstan" },
  "20": { iso: "EG", lg: "ar", mcc: "602", mnc: "001", name: "Egypt" },
  "27": { iso: "ZA", lg: "en", mcc: "655", mnc: "001", name: "South Africa" },
  "30": { iso: "GR", lg: "el", mcc: "202", mnc: "001", name: "Greece" },
  "31": { iso: "NL", lg: "nl", mcc: "204", mnc: "004", name: "Netherlands" },
  "32": { iso: "BE", lg: "nl", mcc: "206", mnc: "001", name: "Belgium" },
  "33": { iso: "FR", lg: "fr", mcc: "208", mnc: "001", name: "France" },
  "34": { iso: "ES", lg: "es", mcc: "214", mnc: "001", name: "Spain" },
  "36": { iso: "HU", lg: "hu", mcc: "216", mnc: "001", name: "Hungary" },
  "39": { iso: "IT", lg: "it", mcc: "222", mnc: "001", name: "Italy" },
  "40": { iso: "RO", lg: "ro", mcc: "226", mnc: "001", name: "Romania" },
  "41": { iso: "CH", lg: "de", mcc: "228", mnc: "001", name: "Switzerland" },
  "43": { iso: "AT", lg: "de", mcc: "232", mnc: "001", name: "Austria" },
  "44": { iso: "GB", lg: "en", mcc: "234", mnc: "015", name: "United Kingdom" },
  "45": { iso: "DK", lg: "da", mcc: "238", mnc: "001", name: "Denmark" },
  "46": { iso: "SE", lg: "sv", mcc: "240", mnc: "001", name: "Sweden" },
  "47": { iso: "NO", lg: "nb", mcc: "242", mnc: "001", name: "Norway" },
  "48": { iso: "PL", lg: "pl", mcc: "260", mnc: "001", name: "Poland" },
  "49": { iso: "DE", lg: "de", mcc: "262", mnc: "001", name: "Germany" },
  "51": { iso: "PE", lg: "es", mcc: "716", mnc: "006", name: "Peru" },
  "52": { iso: "MX", lg: "es", mcc: "334", mnc: "020", name: "Mexico" },
  "53": { iso: "CU", lg: "es", mcc: "368", mnc: "001", name: "Cuba" },
  "54": { iso: "AR", lg: "es", mcc: "722", mnc: "310", name: "Argentina" },
  "55": { iso: "BR", lg: "pt", mcc: "724", mnc: "005", name: "Brazil" },
  "56": { iso: "CL", lg: "es", mcc: "730", mnc: "001", name: "Chile" },
  "57": { iso: "CO", lg: "es", mcc: "732", mnc: "101", name: "Colombia" },
  "58": { iso: "VE", lg: "es", mcc: "734", mnc: "004", name: "Venezuela" },
  "60": { iso: "MY", lg: "ms", mcc: "502", mnc: "012", name: "Malaysia" },
  "61": { iso: "AU", lg: "en", mcc: "505", mnc: "001", name: "Australia" },
  "62": { iso: "ID", lg: "id", mcc: "510", mnc: "010", name: "Indonesia" },
  "63": { iso: "PH", lg: "en", mcc: "515", mnc: "002", name: "Philippines" },
  "64": { iso: "NZ", lg: "en", mcc: "530", mnc: "001", name: "New Zealand" },
  "65": { iso: "SG", lg: "en", mcc: "525", mnc: "001", name: "Singapore" },
  "66": { iso: "TH", lg: "th", mcc: "520", mnc: "001", name: "Thailand" },
  "81": { iso: "JP", lg: "ja", mcc: "440", mnc: "010", name: "Japan" },
  "82": { iso: "KR", lg: "ko", mcc: "450", mnc: "005", name: "South Korea" },
  "84": { iso: "VN", lg: "vi", mcc: "452", mnc: "001", name: "Vietnam" },
  "86": { iso: "CN", lg: "zh", mcc: "460", mnc: "000", name: "China" },
  "90": { iso: "TR", lg: "tr", mcc: "286", mnc: "001", name: "Turkey" },
  "91": { iso: "IN", lg: "en", mcc: "404", mnc: "010", name: "India" },
  "92": { iso: "PK", lg: "ur", mcc: "410", mnc: "001", name: "Pakistan" },
  "93": { iso: "AF", lg: "fa", mcc: "412", mnc: "001", name: "Afghanistan" },
  "94": { iso: "LK", lg: "en", mcc: "413", mnc: "001", name: "Sri Lanka" },
  "95": { iso: "MM", lg: "my", mcc: "414", mnc: "001", name: "Myanmar" },
  "98": { iso: "IR", lg: "fa", mcc: "432", mnc: "011", name: "Iran" },
  "211": { iso: "SS", lg: "en", mcc: "659", mnc: "002", name: "South Sudan" },
  "212": { iso: "MA", lg: "ar", mcc: "604", mnc: "001", name: "Morocco" },
  "213": { iso: "DZ", lg: "ar", mcc: "603", mnc: "001", name: "Algeria" },
  "216": { iso: "TN", lg: "ar", mcc: "605", mnc: "001", name: "Tunisia" },
  "218": { iso: "LY", lg: "ar", mcc: "606", mnc: "000", name: "Libya" },
  "220": { iso: "GM", lg: "en", mcc: "607", mnc: "001", name: "Gambia" },
  "221": { iso: "SN", lg: "fr", mcc: "608", mnc: "001", name: "Senegal" },
  "222": { iso: "MR", lg: "ar", mcc: "609", mnc: "001", name: "Mauritania" },
  "223": { iso: "ML", lg: "fr", mcc: "610", mnc: "001", name: "Mali" },
  "224": { iso: "GN", lg: "fr", mcc: "611", mnc: "001", name: "Guinea" },
  "225": { iso: "CI", lg: "fr", mcc: "612", mnc: "003", name: "Ivory Coast" },
  "226": { iso: "BF", lg: "fr", mcc: "613", mnc: "002", name: "Burkina Faso" },
  "227": { iso: "NE", lg: "fr", mcc: "614", mnc: "002", name: "Niger" },
  "228": { iso: "TG", lg: "fr", mcc: "615", mnc: "001", name: "Togo" },
  "229": { iso: "BJ", lg: "fr", mcc: "616", mnc: "002", name: "Benin" },
  "230": { iso: "MU", lg: "en", mcc: "617", mnc: "001", name: "Mauritius" },
  "231": { iso: "LR", lg: "en", mcc: "618", mnc: "001", name: "Liberia" },
  "232": { iso: "SL", lg: "en", mcc: "619", mnc: "001", name: "Sierra Leone" },
  "233": { iso: "GH", lg: "en", mcc: "620", mnc: "001", name: "Ghana" },
  "234": { iso: "NG", lg: "en", mcc: "621", mnc: "030", name: "Nigeria" },
  "235": { iso: "TD", lg: "fr", mcc: "622", mnc: "001", name: "Chad" },
  "236": { iso: "CF", lg: "fr", mcc: "623", mnc: "001", name: "Central African Republic" },
  "237": { iso: "CM", lg: "fr", mcc: "624", mnc: "001", name: "Cameroon" },
  "238": { iso: "CV", lg: "pt", mcc: "625", mnc: "001", name: "Cape Verde" },
  "240": { iso: "GQ", lg: "es", mcc: "627", mnc: "001", name: "Equatorial Guinea" },
  "241": { iso: "GA", lg: "fr", mcc: "628", mnc: "001", name: "Gabon" },
  "242": { iso: "CG", lg: "fr", mcc: "629", mnc: "001", name: "Republic of the Congo" },
  "243": { iso: "CD", lg: "fr", mcc: "630", mnc: "001", name: "DR Congo" },
  "244": { iso: "AO", lg: "pt", mcc: "631", mnc: "002", name: "Angola" },
  "245": { iso: "GW", lg: "pt", mcc: "632", mnc: "002", name: "Guinea-Bissau" },
  "248": { iso: "SC", lg: "en", mcc: "633", mnc: "001", name: "Seychelles" },
  "249": { iso: "SD", lg: "ar", mcc: "634", mnc: "001", name: "Sudan" },
  "250": { iso: "RW", lg: "en", mcc: "635", mnc: "010", name: "Rwanda" },
  "251": { iso: "ET", lg: "am", mcc: "636", mnc: "001", name: "Ethiopia" },
  "252": { iso: "SO", lg: "so", mcc: "637", mnc: "001", name: "Somalia" },
  "253": { iso: "DJ", lg: "fr", mcc: "638", mnc: "001", name: "Djibouti" },
  "254": { iso: "KE", lg: "en", mcc: "639", mnc: "002", name: "Kenya" },
  "255": { iso: "TZ", lg: "sw", mcc: "640", mnc: "002", name: "Tanzania" },
  "256": { iso: "UG", lg: "en", mcc: "641", mnc: "010", name: "Uganda" },
  "257": { iso: "BI", lg: "fr", mcc: "642", mnc: "001", name: "Burundi" },
  "258": { iso: "MZ", lg: "pt", mcc: "643", mnc: "001", name: "Mozambique" },
  "260": { iso: "ZM", lg: "en", mcc: "645", mnc: "001", name: "Zambia" },
  "261": { iso: "MG", lg: "fr", mcc: "646", mnc: "001", name: "Madagascar" },
  "262": { iso: "RE", lg: "fr", mcc: "647", mnc: "010", name: "Reunion" },
  "263": { iso: "ZW", lg: "en", mcc: "648", mnc: "001", name: "Zimbabwe" },
  "264": { iso: "NA", lg: "en", mcc: "649", mnc: "001", name: "Namibia" },
  "265": { iso: "MW", lg: "en", mcc: "650", mnc: "001", name: "Malawi" },
  "266": { iso: "LS", lg: "en", mcc: "651", mnc: "001", name: "Lesotho" },
  "267": { iso: "BW", lg: "en", mcc: "652", mnc: "001", name: "Botswana" },
  "268": { iso: "SZ", lg: "en", mcc: "653", mnc: "010", name: "Eswatini" },
  "269": { iso: "KM", lg: "fr", mcc: "654", mnc: "001", name: "Comoros" },
  "351": { iso: "PT", lg: "pt", mcc: "268", mnc: "001", name: "Portugal" },
  "352": { iso: "LU", lg: "fr", mcc: "270", mnc: "001", name: "Luxembourg" },
  "353": { iso: "IE", lg: "en", mcc: "272", mnc: "001", name: "Ireland" },
  "354": { iso: "IS", lg: "is", mcc: "274", mnc: "001", name: "Iceland" },
  "355": { iso: "AL", lg: "sq", mcc: "276", mnc: "001", name: "Albania" },
  "356": { iso: "MT", lg: "en", mcc: "278", mnc: "001", name: "Malta" },
  "357": { iso: "CY", lg: "el", mcc: "280", mnc: "001", name: "Cyprus" },
  "358": { iso: "FI", lg: "fi", mcc: "244", mnc: "005", name: "Finland" },
  "359": { iso: "BG", lg: "bg", mcc: "284", mnc: "001", name: "Bulgaria" },
  "370": { iso: "LT", lg: "lt", mcc: "246", mnc: "001", name: "Lithuania" },
  "371": { iso: "LV", lg: "lv", mcc: "247", mnc: "001", name: "Latvia" },
  "372": { iso: "EE", lg: "et", mcc: "248", mnc: "001", name: "Estonia" },
  "373": { iso: "MD", lg: "ro", mcc: "259", mnc: "001", name: "Moldova" },
  "374": { iso: "AM", lg: "hy", mcc: "283", mnc: "001", name: "Armenia" },
  "375": { iso: "BY", lg: "ru", mcc: "257", mnc: "001", name: "Belarus" },
  "376": { iso: "AD", lg: "ca", mcc: "213", mnc: "003", name: "Andorra" },
  "377": { iso: "MC", lg: "fr", mcc: "212", mnc: "010", name: "Monaco" },
  "380": { iso: "UA", lg: "uk", mcc: "255", mnc: "001", name: "Ukraine" },
  "381": { iso: "RS", lg: "sr", mcc: "220", mnc: "001", name: "Serbia" },
  "382": { iso: "ME", lg: "sr", mcc: "297", mnc: "001", name: "Montenegro" },
  "383": { iso: "XK", lg: "sq", mcc: "221", mnc: "001", name: "Kosovo" },
  "385": { iso: "HR", lg: "hr", mcc: "219", mnc: "001", name: "Croatia" },
  "386": { iso: "SI", lg: "sl", mcc: "293", mnc: "040", name: "Slovenia" },
  "387": { iso: "BA", lg: "bs", mcc: "218", mnc: "090", name: "Bosnia and Herzegovina" },
  "389": { iso: "MK", lg: "mk", mcc: "294", mnc: "001", name: "North Macedonia" },
  "420": { iso: "CZ", lg: "cs", mcc: "230", mnc: "001", name: "Czech Republic" },
  "421": { iso: "SK", lg: "sk", mcc: "231", mnc: "001", name: "Slovakia" },
  "423": { iso: "LI", lg: "de", mcc: "295", mnc: "001", name: "Liechtenstein" },
  "501": { iso: "BZ", lg: "en", mcc: "702", mnc: "067", name: "Belize" },
  "502": { iso: "GT", lg: "es", mcc: "704", mnc: "001", name: "Guatemala" },
  "503": { iso: "SV", lg: "es", mcc: "706", mnc: "001", name: "El Salvador" },
  "504": { iso: "HN", lg: "es", mcc: "708", mnc: "001", name: "Honduras" },
  "505": { iso: "NI", lg: "es", mcc: "710", mnc: "021", name: "Nicaragua" },
  "506": { iso: "CR", lg: "es", mcc: "712", mnc: "001", name: "Costa Rica" },
  "507": { iso: "PA", lg: "es", mcc: "714", mnc: "001", name: "Panama" },
  "509": { iso: "HT", lg: "fr", mcc: "372", mnc: "001", name: "Haiti" },
  "591": { iso: "BO", lg: "es", mcc: "736", mnc: "001", name: "Bolivia" },
  "592": { iso: "GY", lg: "en", mcc: "738", mnc: "001", name: "Guyana" },
  "593": { iso: "EC", lg: "es", mcc: "740", mnc: "000", name: "Ecuador" },
  "595": { iso: "PY", lg: "es", mcc: "744", mnc: "001", name: "Paraguay" },
  "597": { iso: "SR", lg: "nl", mcc: "746", mnc: "002", name: "Suriname" },
  "598": { iso: "UY", lg: "es", mcc: "748", mnc: "001", name: "Uruguay" },
  "599": { iso: "CW", lg: "nl", mcc: "362", mnc: "051", name: "Curacao" },
  "670": { iso: "TL", lg: "pt", mcc: "514", mnc: "002", name: "Timor-Leste" },
  "673": { iso: "BN", lg: "ms", mcc: "528", mnc: "011", name: "Brunei" },
  "675": { iso: "PG", lg: "en", mcc: "537", mnc: "001", name: "Papua New Guinea" },
  "676": { iso: "TO", lg: "en", mcc: "539", mnc: "001", name: "Tonga" },
  "677": { iso: "SB", lg: "en", mcc: "540", mnc: "001", name: "Solomon Islands" },
  "678": { iso: "VU", lg: "en", mcc: "541", mnc: "001", name: "Vanuatu" },
  "679": { iso: "FJ", lg: "en", mcc: "542", mnc: "001", name: "Fiji" },
  "685": { iso: "WS", lg: "en", mcc: "549", mnc: "001", name: "Samoa" },
  "852": { iso: "HK", lg: "zh", mcc: "454", mnc: "000", name: "Hong Kong" },
  "853": { iso: "MO", lg: "zh", mcc: "455", mnc: "001", name: "Macau" },
  "855": { iso: "KH", lg: "km", mcc: "456", mnc: "001", name: "Cambodia" },
  "856": { iso: "LA", lg: "lo", mcc: "457", mnc: "001", name: "Laos" },
  "880": { iso: "BD", lg: "bn", mcc: "470", mnc: "001", name: "Bangladesh" },
  "886": { iso: "TW", lg: "zh", mcc: "466", mnc: "092", name: "Taiwan" },
  "960": { iso: "MV", lg: "dv", mcc: "472", mnc: "001", name: "Maldives" },
  "961": { iso: "LB", lg: "ar", mcc: "415", mnc: "001", name: "Lebanon" },
  "962": { iso: "JO", lg: "ar", mcc: "416", mnc: "001", name: "Jordan" },
  "963": { iso: "SY", lg: "ar", mcc: "417", mnc: "001", name: "Syria" },
  "964": { iso: "IQ", lg: "ar", mcc: "418", mnc: "005", name: "Iraq" },
  "965": { iso: "KW", lg: "ar", mcc: "419", mnc: "002", name: "Kuwait" },
  "966": { iso: "SA", lg: "ar", mcc: "420", mnc: "001", name: "Saudi Arabia" },
  "967": { iso: "YE", lg: "ar", mcc: "421", mnc: "001", name: "Yemen" },
  "968": { iso: "OM", lg: "ar", mcc: "422", mnc: "002", name: "Oman" },
  "970": { iso: "PS", lg: "ar", mcc: "425", mnc: "005", name: "Palestine" },
  "971": { iso: "AE", lg: "ar", mcc: "424", mnc: "002", name: "United Arab Emirates" },
  "972": { iso: "IL", lg: "he", mcc: "425", mnc: "001", name: "Israel" },
  "973": { iso: "BH", lg: "ar", mcc: "426", mnc: "001", name: "Bahrain" },
  "974": { iso: "QA", lg: "ar", mcc: "427", mnc: "001", name: "Qatar" },
  "975": { iso: "BT", lg: "dz", mcc: "402", mnc: "011", name: "Bhutan" },
  "976": { iso: "MN", lg: "mn", mcc: "428", mnc: "099", name: "Mongolia" },
  "977": { iso: "NP", lg: "ne", mcc: "429", mnc: "001", name: "Nepal" },
  "992": { iso: "TJ", lg: "tg", mcc: "436", mnc: "001", name: "Tajikistan" },
  "993": { iso: "TM", lg: "tk", mcc: "438", mnc: "001", name: "Turkmenistan" },
  "994": { iso: "AZ", lg: "az", mcc: "400", mnc: "001", name: "Azerbaijan" },
  "995": { iso: "GE", lg: "ka", mcc: "282", mnc: "001", name: "Georgia" },
  "996": { iso: "KG", lg: "ky", mcc: "437", mnc: "001", name: "Kyrgyzstan" },
  "998": { iso: "UZ", lg: "uz", mcc: "434", mnc: "004", name: "Uzbekistan" }
};

const ISO_TO_CC = Object.fromEntries(
  Object.entries(COUNTRY_PROFILES).filter(([k]) => !k.includes("-")).map(([cc, meta]) => [meta.iso.toUpperCase(), cc])
);

function resolveCountryProfile(cc, nationalNumber = "") {
  const cleanCc = String(cc).replace(/\D/g, "");
  const cleanIn = String(nationalNumber).replace(/\D/g, "");
  if (cleanCc === "1") {
    const area = cleanIn.slice(0, 3);
    if (COUNTRY_PROFILES[`1-${area}`]) {
      return COUNTRY_PROFILES[`1-${area}`];
    }
    if (CANADA_AREA_CODES.has(area)) {
      return COUNTRY_PROFILES["1-CA"];
    }
    const subMcc = MCC_MAP[`1-${area}`];
    if (subMcc) {
      return { iso: "US", lg: "en", mcc: String(subMcc).padStart(3, "0"), mnc: "001", name: `NANP (+1-${area})` };
    }
    return COUNTRY_PROFILES["1"];
  }
  if (cleanCc === "7") {
    if (cleanIn.startsWith("6") || cleanIn.startsWith("7")) {
      return COUNTRY_PROFILES["7-KZ"];
    }
    return COUNTRY_PROFILES["7"];
  }
  if (COUNTRY_PROFILES[cleanCc]) {
    return COUNTRY_PROFILES[cleanCc];
  }
  const rawMcc = MCC_MAP[cleanCc] || 310;
  return {
    iso: "US",
    lg: "en",
    mcc: String(rawMcc).padStart(3, "0"),
    mnc: "001",
    name: `Country (+${cleanCc})`
  };
}

function extractFirstSmartPhoneToken(dirtyStr) {
  let line = String(dirtyStr || "").trim();
  if (!line) return "";
  const waMeMatch = line.match(/wa\.me\/(\+?[\d\-]{7,18})/i);
  if (waMeMatch) {
    return waMeMatch[1];
  }
  line = line.replace(/[\(\[\{]([^)\]\}]+)[\)\]\}]/g, (full, inner) => {
    const trimmed = inner.trim();
    if (/[a-zA-Z]/.test(trimmed) || /^(199\d|20[0-3]\d)$/.test(trimmed)) {
      return " | ";
    }
    return full;
  });
  line = line.replace(/^\s*(?:no\.?\s*|#\s*)?\d{1,4}\s*[\.\)\:\-]\s*(?=[\+\d])/i, "");
  const candidateRegex = /(?:\+|00)?\d(?:[\d\-\.\(\)]|\s(?=[\d\(])){5,22}\d/g;
  const matches = line.match(candidateRegex) || [];
  for (const rawCandidate of matches) {
    const hasPlus = rawCandidate.trim().startsWith("+");
    const spaceParts = rawCandidate.trim().split(/\s+/);
    let accumulatedDigits = "";
    for (let i = 0; i < spaceParts.length; i++) {
      const partDigits = spaceParts[i].replace(/\D/g, "");
      if (!partDigits) continue;
      if (accumulatedDigits.length >= 9) {
        if (/^(199\d|20[0-3]\d)$/.test(partDigits) || accumulatedDigits.length + partDigits.length > 15) {
          break;
        }
      }
      if (accumulatedDigits.length + partDigits.length > 15) {
        break;
      }
      accumulatedDigits += partDigits;
    }
    if (accumulatedDigits.length >= 7 && accumulatedDigits.length <= 15) {
      return (hasPlus ? "+" : "") + accumulatedDigits;
    }
  }
  return line;
}

function parsePhoneNumber(rawPhone, explicitCc = null, explicitIn = null, defaultCountry = null) {
  if (explicitCc && explicitIn) {
    const cleanCc = String(explicitCc).replace(/\D/g, "");
    let cleanIn = String(explicitIn).replace(/\D/g, "");
    if (cleanIn.startsWith("0") && cleanCc !== "39") {
      cleanIn = cleanIn.slice(1);
    }
    const profile = resolveCountryProfile(cleanCc, cleanIn);
    return {
      valid: Boolean(cleanCc && cleanIn.length >= 4),
      cc: cleanCc,
      in: cleanIn,
      full: cleanCc + cleanIn,
      mcc: String(profile.mcc).padStart(3, "0"),
      mnc: String(profile.mnc).padStart(3, "0"),
      iso: profile.iso,
      lg: profile.lg,
      country_name: profile.name
    };
  }
  const smartToken = extractFirstSmartPhoneToken(rawPhone);
  const hasPlus = smartToken.startsWith("+");
  let digits = smartToken.replace(/\D/g, "");
  if (!digits || digits.length < 7) {
    return { valid: false, error: "Phone number too short or empty" };
  }
  if (!hasPlus && digits.startsWith("00") && digits.length >= 9) {
    digits = digits.slice(2);
  }
  if (!hasPlus && digits.startsWith("0")) {
    let fallbackCc = null;
    if (defaultCountry) {
      const upper = String(defaultCountry).trim().toUpperCase();
      fallbackCc = ISO_TO_CC[upper] || String(defaultCountry).replace(/\D/g, "") || null;
    } else if (digits.startsWith("08") && digits.length >= 9 && digits.length <= 14) {
      fallbackCc = "62";
    }
    if (fallbackCc) {
      digits = fallbackCc + digits.slice(1);
    }
  }
  for (let len = 3; len >= 1; len--) {
    const prefix = digits.slice(0, len);
    if (Object.prototype.hasOwnProperty.call(MCC_MAP, prefix)) {
      let national = digits.slice(len);
      if (national.startsWith("0") && prefix !== "39" && national.length >= 8) {
        national = national.slice(1);
      }
      if (national.length >= 4 && national.length <= 14) {
        const profile = resolveCountryProfile(prefix, national);
        return {
          valid: true,
          cc: prefix,
          in: national,
          full: prefix + national,
          mcc: String(profile.mcc).padStart(3, "0"),
          mnc: String(profile.mnc).padStart(3, "0"),
          iso: profile.iso,
          lg: profile.lg,
          country_name: profile.name
        };
      }
    }
  }
  return { valid: false, error: "Unrecognized country code prefix" };
}

module.exports = {
  MCC_MAP,
  CANADA_AREA_CODES,
  COUNTRY_PROFILES,
  ISO_TO_CC,
  resolveCountryProfile,
  extractFirstSmartPhoneToken,
  parsePhoneNumber
};
