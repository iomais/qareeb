package com.islam.qareeb;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** A full emoji picker in the WhatsApp shape: search, category strip, big scrollable grid.
 *  Everything is unicode text, so there is no image asset and no library. */
public class EmojiPicker {

    public interface Pick { void onPick(String emoji); }

    static final int C_GREEN = 0xFF0D8563, C_TEXT = 0xFF123A31, C_LIGHT = 0xFFEAF7F1,
            C_WHITE = 0xFFFFFFFF, C_LINE = 0xFFE2EFE9, C_HINT = 0xFF8FA8A1;

    static final String[] NAMES = {"وجوه", "أيدي وأشخاص", "حيوانات وطبيعة", "أكل وشرب",
            "أنشطة", "سفر", "أشياء", "رموز", "أعلام"};

    /** One entry per emoji: "emoji:keyword,كلمة" — keywords in English and Arabic for the search box. */
    static final String[] DATA = {
        "😀:smile,ضحك,ابتسامة;😃:smile,سعادة;😄:happy,فرح;😁:grin,ضحكة;😆:laugh,ضحك;😅:sweat,عرق;"
        + "🤣:rofl,ضحك شديد;😂:joy,ضحك,دموع;🙂:smile,ابتسامة خفيفة;🙃:upside,مقلوب;😉:wink,غمزة;"
        + "😊:blush,خجل,سعادة;😇:angel,ملاك;🥰:love,حب;😍:heart eyes,حب,عينين;🤩:star,نجوم,انبهار;"
        + "😘:kiss,بوسة;😗:kiss,بوسة;😚:kiss,بوسة;😙:kiss,بوسة;😋:yummy,لذيذ;😛:tongue,لسان;"
        + "😜:wink tongue,غمزة;🤪:crazy,مجنون;😝:tongue,لسان;🤑:money,فلوس;🤗:hug,حضن;🤭:oops,كسوف;"
        + "🤫:quiet,سكوت;🤔:think,تفكير;🤐:zip,مقفول;🤨:raised brow,استغراب;😐:neutral,عادي;"
        + "😑:blank,مش متأثر;😶:silent,ساكت;😏:smirk,مبتسم بخبث;😒:unamused,زهقان;🙄:eye roll,تعبير;"
        + "😬:grimace,محرج;🤥:lie,كذب;😌:relieved,مرتاح;😔:sad,زعلان;😪:sleepy,نعسان;🤤:drool,لعاب;"
        + "😴:sleep,نوم;😷:mask,كمامة;🤒:sick,تعبان;🤕:hurt,مصاب;🤢:nausea,مقرف;🤮:vomit,ترجيع;"
        + "🤧:sneeze,عطس;🥵:hot,حر;🥶:cold,برد;🥴:woozy,دوخة;😵:dizzy,دوار;🤯:explode,انفجار;"
        + "🤠:cowboy,كاوبوي;🥳:party,حفلة;😎:cool,نضارة,تمام;🤓:nerd,مذاكرة;🧐:monocle,تدقيق;"
        + "😕:confused,مرتبك;😟:worried,قلقان;🙁:sad,زعل;😮:wow,اندهاش,متفاجئ;😯:hushed,متفاجئ;"
        + "😲:astonished,مصدوم;😳:flushed,كسوف;🥺:pleading,رجاء;😦:frown,زعل;😧:anguish,ألم;"
        + "😨:fear,خوف;😰:anxious,قلق;😥:sad,زعل;😢:cry,عيط,حزين;😭:sob,عياط;😱:scream,صراخ,رعب;"
        + "😖:confounded,مضايق;😣:persevere,صبر;😞:disappointed,خيبة;😓:sweat,تعب;😩:weary,تعبان;"
        + "😫:tired,إجهاد;🥱:yawn,تثاؤب;😤:triumph,غضب;😡:angry,غضب,زعل;😠:mad,غضب;🤬:swear,شتيمة;"
        + "😈:devil,شيطان;👿:imp,شيطان;💀:skull,جمجمة;💩:poop,براز;🤡:clown,مهرج;👻:ghost,شبح;"
        + "👽:alien,فضائي;🤖:robot,روبوت;😺:cat,قط;😸:cat,قط;😹:cat,قط;😻:cat,قط;🙈:monkey,قرد;"
        + "🙉:monkey,قرد;🙊:monkey,قرد;💋:kiss,بوسة;💔:broken heart,قلب مكسور;❤️:heart,قلب,حب;"
        + "🧡:heart,قلب;💛:heart,قلب;💚:heart,قلب;💙:heart,قلب;💜:heart,قلب;🖤:heart,قلب;"
        + "🤍:heart,قلب;💯:hundred,مية,تمام;💢:anger,غضب;💥:boom,انفجار;💫:dizzy,نجمة;"
        + "💦:sweat,ماء;💨:dash,سرعة;🕳:hole,حفرة;💬:speech,كلام;💭:thought,تفكير;💤:sleep,نوم",

        "👋:wave,سلام,باى;🤚:hand,إيد;🖐:hand,إيد;✋:hand,إيد;🖖:vulcan,تحية;👌:ok,تمام;"
        + "🤌:pinch,إيد;🤏:pinch,شوية;✌️:victory,نصر;🤞:cross,أمل;🤟:love you,حب;🤘:rock,روك;"
        + "🤙:call,اتصال;👈:point,سهم;👉:point,سهم;👆:up,فوق;🖕:middle,شتيمة;👇:down,تحت;"
        + "☝️:up,فوق;👍:like,تمام,موافق;👎:dislike,رفض;✊:fist,قبضة;👊:punch,لكمة;🤛:fist,قبضة;"
        + "🤜:fist,قبضة;👏:clap,تصفيق;🙌:raise,تحية;👐:open,إيدين;🤲:pray,دعاء;🤝:shake,اتفاق;"
        + "🙏:pray,شكرا,دعاء;✍️:write,كتابة;💅:nails,مناكير;🤳:selfie,سيلفي;💪:muscle,عضلات,قوة;"
        + "🦾:arm,ذراع;🦵:leg,رجل;🦶:foot,قدم;👂:ear,ودن;👃:nose,مناخير;🧠:brain,مخ;🦷:tooth,سنة;"
        + "👀:eyes,عيون;👁:eye,عين;👅:tongue,لسان;👄:mouth,بوق;👶:baby,بيبي;🧒:child,طفل;"
        + "👦:boy,ولد;👧:girl,بنت;🧑:person,شخص;👨:man,راجل;👩:woman,ست;🧓:old,عجوز;"
        + "👮:police,شرطة;🕵️:detective,محقق;💂:guard,حارس;👷:worker,عامل;🤴:prince,أمير;"
        + "👸:princess,أميرة;👳:turban,عمامة;🧕:hijab,حجاب;🤵:suit,بدلة;👰:bride,عروسة;"
        + "🤰:pregnant,حامل;🧔:beard,دقن;👨‍💻:developer,مبرمج,كمبيوتر;👩‍💻:developer,مبرمجة;"
        + "👨‍🍳:chef,طباخ;👩‍⚕️:doctor,دكتورة;👨‍⚕️:doctor,دكتور;🧑‍🏫:teacher,مدرس;"
        + "🏃:run,جري;🚶:walk,مشي;🧍:stand,واقف;🧎:kneel,ساجد;👫:couple,اتنين;👨‍👩‍👧:family,عيلة;"
        + "👨‍👩‍👧‍👦:family,عيلة;💃:dance,رقص;🕺:dance,رقص",

        "🐶:dog,كلب;🐱:cat,قطة;🐭:mouse,فار;🐹:hamster,هامستر;🐰:rabbit,أرنب;🦊:fox,تعلب;"
        + "🐻:bear,دب;🐼:panda,باندا;🐨:koala,كوالا;🐯:tiger,نمر;🦁:lion,أسد;🐮:cow,بقرة;"
        + "🐷:pig,خنزير;🐸:frog,ضفدع;🐵:monkey,قرد;🐔:chicken,فرخة;🐧:penguin,بطريق;🐦:bird,عصفورة;"
        + "🐤:chick,كتكوت;🦆:duck,بطة;🦅:eagle,نسر;🦉:owl,بومة;🦇:bat,خفاش;🐺:wolf,ذيب;"
        + "🐗:boar,خنزير بري;🐴:horse,حصان;🦄:unicorn,يونيكورن;🐝:bee,نحلة;🐛:bug,حشرة;"
        + "🦋:butterfly,فراشة;🐌:snail,حلزون;🐞:ladybug,دعسوقة;🐜:ant,نملة;🕷:spider,عنكبوت;"
        + "🦂:scorpion,عقرب;🐢:turtle,سلحفاة;🐍:snake,تعبان;🦎:lizard,برص;🐙:octopus,أخطبوط;"
        + "🦑:squid,كاليماري;🦐:shrimp,جمبري;🦀:crab,كابوريا;🐡:fish,سمكة;🐠:fish,سمكة;"
        + "🐟:fish,سمكة;🐬:dolphin,دولفين;🐳:whale,حوت;🦈:shark,قرش;🐊:crocodile,تمساح;"
        + "🐅:tiger,نمر;🐆:leopard,فهد;🦓:zebra,حمار وحشي;🦍:gorilla,غوريلا;🐘:elephant,فيل;"
        + "🦏:rhino,وحيد القرن;🐪:camel,جمل;🦒:giraffe,زرافة;🐄:cow,بقرة;🐎:horse,حصان;"
        + "🐑:sheep,خروف;🐐:goat,معزة;🦌:deer,غزال;🐕:dog,كلب;🐈:cat,قطة;🐓:rooster,ديك;"
        + "🦃:turkey,ديك رومي;🦚:peacock,طاووس;🦜:parrot,بغبغان;🐇:rabbit,أرنب;🦔:hedgehog,قنفذ;"
        + "🌵:cactus,صبار;🎄:tree,شجرة كريسماس;🌲:tree,شجرة;🌳:tree,شجرة;🌴:palm,نخلة;"
        + "🌱:seedling,شتلة;🌿:herb,عشب;☘️:clover,برسيم;🍀:clover,حظ;🎍:bamboo,بامبو;"
        + "🌾:wheat,قمح;🌷:tulip,توليب;🌹:rose,وردة;🌺:flower,زهرة;🌸:blossom,زهرة;"
        + "🌼:flower,زهرة;🌻:sunflower,عباد الشمس;🌞:sun,شمس;🌝:moon,قمر;🌚:moon,قمر;"
        + "🌙:moon,هلال;⭐:star,نجمة;🌟:star,نجمة;✨:sparkles,لمعة;⚡:bolt,برق;🔥:fire,نار;"
        + "🌈:rainbow,قوس قزح;☀️:sun,شمس;⛅:cloud,سحابة;☁️:cloud,سحابة;🌧:rain,مطر;"
        + "⛈:storm,عاصفة;❄️:snow,تلج;☃️:snowman,رجل تلج;🌊:wave,موج;💧:drop,نقطة مية;"
        + "🌍:earth,الأرض;🌎:earth,الأرض;🌏:earth,الأرض;🌕:moon,قمر",

        "🍏:apple,تفاحة;🍎:apple,تفاحة;🍐:pear,كمثرى;🍊:orange,برتقال;🍋:lemon,ليمون;"
        + "🍌:banana,موز;🍉:watermelon,بطيخ;🍇:grapes,عنب;🍓:strawberry,فراولة;🫐:blueberry,بلوبيري;"
        + "🍒:cherry,كرز;🍑:peach,خوخ;🥭:mango,مانجا;🍍:pineapple,أناناس;🥥:coconut,جوز هند;"
        + "🥝:kiwi,كيوي;🍅:tomato,طماطم;🍆:eggplant,باذنجان;🥑:avocado,أفوكادو;🥦:broccoli,بروكلي;"
        + "🥬:lettuce,خس;🥒:cucumber,خيار;🌶:pepper,شطة;🫑:pepper,فلفل;🌽:corn,درة;🥕:carrot,جزر;"
        + "🧄:garlic,توم;🧅:onion,بصل;🥔:potato,بطاطس;🍠:sweet potato,بطاطا;🥐:croissant,كرواسون;"
        + "🍞:bread,عيش;🥖:baguette,عيش فرنساوي;🥨:pretzel,بريتزل;🧀:cheese,جبنة;🥚:egg,بيضة;"
        + "🍳:egg,بيض مقلي;🧈:butter,زبدة;🥞:pancake,بان كيك;🧇:waffle,وافل;🥓:bacon,بيكون;"
        + "🍔:burger,برجر;🍟:fries,بطاطس;🍕:pizza,بيتزا;🌭:hotdog,هوت دوج;🥪:sandwich,ساندوتش;"
        + "🌮:taco,تاكو;🌯:burrito,بوريتو;🥙:shawarma,شاورما;🧆:falafel,طعمية;🥘:pan,طاسة;"
        + "🍲:stew,شوربة;🍛:curry,كاري;🍜:noodles,نودلز;🍝:pasta,مكرونة;🍣:sushi,سوشي;"
        + "🍱:bento,بينتو;🍚:rice,رز;🍙:onigiri,أونيجيري;🥟:dumpling,محشي;🦐:shrimp,جمبري;"
        + "🍤:shrimp,جمبري مقلي;🍗:chicken,فراخ;🍖:meat,لحمة;🥩:steak,ستيك;🐟:fish,سمك;"
        + "🍰:cake,تورتة;🎂:cake,تورتة عيد;🧁:cupcake,كب كيك;🥧:pie,فطيرة;🍫:chocolate,شوكولاتة;"
        + "🍬:candy,حلاوة;🍭:lollipop,مصاصة;🍮:pudding,كريم كراميل;🍯:honey,عسل;🍦:ice cream,آيس كريم;"
        + "🍨:ice cream,آيس كريم;🍧:ice,آيس;🥤:drink,مشروب;🧃:juice,عصير;🧋:bubble tea,شاي لبن;"
        + "☕:coffee,قهوة;🍵:tea,شاي;🧉:mate,متة;🥛:milk,لبن;🍺:beer,بيرة;🍻:beer,بيرة;"
        + "🍷:wine,نبيت;🥂:champagne,شامبانيا;🍾:champagne,شامبانيا;💧:water,مية",

        "⚽:football,كورة قدم;🏀:basketball,كورة سلة;🏈:football,فوتبول;⚾:baseball,بيسبول;"
        + "🎾:tennis,تنس;🏐:volleyball,كرة طائرة;🏉:rugby,رجبي;🎱:billiards,بلياردو;"
        + "🏓:ping pong,تنس طاولة;🏸:badminton,ريشة;🥊:boxing,ملاكمة;🥋:karate,كاراتيه;"
        + "⛳:golf,جولف;🏹:archery,رماية;🎣:fishing,صيد;🤿:diving,غوص;🎽:running,جري;"
        + "🛹:skate,سكيت;🛼:skates,رولر;🎿:ski,تزحلق;🏂:snowboard,سنوبورد;🏋️:gym,جيم;"
        + "🤸:gymnastics,جمباز;🤺:fencing,مبارزة;🤾:handball,كرة يد;🏌️:golf,جولف;🏇:horse,فروسية;"
        + "🧘:yoga,يوجا;🏄:surf,سيرف;🏊:swim,سباحة;🚴:bike,عجلة;🚵:bike,عجلة جبل;"
        + "🎮:game,لعبة;🕹:joystick,لعبة;🎲:dice,نرد;🧩:puzzle,بازل;🎯:dart,هدف;"
        + "🎳:bowling,بولينج;🎰:slot,سلوت;🎪:circus,سيرك;🎭:theater,مسرح;🎨:art,رسم;"
        + "🎬:movie,فيلم;🎤:mic,مايك;🎧:headphones,هيدفون;🎼:music,موسيقى;🎹:piano,بيانو;"
        + "🥁:drum,طبل;🎸:guitar,جيتار;🎺:trumpet,ترومبيت;🎻:violin,كمان;🎉:party,حفلة;"
        + "🎊:confetti,احتفال;🎁:gift,هدية;🏆:trophy,كأس;🥇:gold,دهب;🥈:silver,فضة;"
        + "🥉:bronze,برونز;🎖:medal,ميدالية;🎗:ribbon,شريطة;🎫:ticket,تذكرة;🎟:ticket,تذكرة",

        "🚗:car,عربية;🚕:taxi,تاكسي;🚙:car,عربية;🚌:bus,أتوبيس;🚎:bus,ترام;🏎:race car,عربية سباق;"
        + "🚓:police,شرطة;🚑:ambulance,إسعاف;🚒:fire,مطافي;🚐:van,فان;🛻:pickup,بيك أب;"
        + "🚚:truck,شاحنة;🚛:truck,نقل;🚜:tractor,تراكتور;🛵:scooter,سكوتر;🏍:motorcycle,موتوسيكل;"
        + "🚲:bike,عجلة;🛴:scooter,سكوتر;🚨:siren,سارينة;🚔:police,شرطة;🚍:bus,أتوبيس;"
        + "✈️:plane,طيارة;🛫:takeoff,إقلاع;🛬:landing,هبوط;🚀:rocket,صاروخ;🛸:ufo,طبق طائر;"
        + "🚁:helicopter,هليكوبتر;⛵:boat,مركب;🚤:boat,لنش;🛳:ship,سفينة;⚓:anchor,مرساة;"
        + "🚢:ship,سفينة;🏝:island,جزيرة;🏖:beach,بحر;🏜:desert,صحراء;🏔:mountain,جبل;"
        + "🗻:mountain,جبل;🏕:camping,كامب;🏠:home,بيت;🏡:home,بيت;🏢:office,مكتب;"
        + "🏥:hospital,مستشفى;🏦:bank,بنك;🏨:hotel,فندق;🏫:school,مدرسة;🕌:mosque,جامع;"
        + "🕋:kaaba,الكعبة;⛪:church,كنيسة;🗼:tokyo,برج;🗽:statue,تمثال الحرية;🌉:bridge,كوبري;"
        + "🎡:ferris,عجلة ملاهي;🎢:coaster,قطار ملاهي;🗺:map,خريطة;🧭:compass,بوصلة;⛺:tent,خيمة;"
        + "🚦:traffic,إشارة;🚥:traffic,إشارة;🛑:stop,قف;🚧:works,أعمال;⛽:fuel,بنزين;"
        + "🅿️:parking,باركينج;🚏:bus stop,موقف",

        "📱:phone,موبايل;💻:laptop,لابتوب;⌨️:keyboard,كيبورد;🖥:desktop,كمبيوتر;🖨:printer,طابعة;"
        + "🖱:mouse,ماوس;💾:floppy,فلوبي;💿:cd,سي دي;📀:dvd,دي في دي;🎥:camera,كاميرا;"
        + "📷:camera,كاميرا;📸:camera,صورة;📹:video,فيديو;📺:tv,تليفزيون;📻:radio,راديو;"
        + "⏰:alarm,منبه;⌚:watch,ساعة;⏳:hourglass,ساعة رملية;🔋:battery,بطارية;🔌:plug,فيشة;"
        + "💡:idea,فكرة,لمبة;🔦:torch,كشاف;🕯:candle,شمعة;🧯:extinguisher,طفاية;💸:money,فلوس;"
        + "💵:money,فلوس;💴:money,فلوس;💶:money,فلوس;💷:money,فلوس;💰:money bag,فلوس;"
        + "💳:card,كارت;🧾:receipt,فاتورة;✉️:mail,رسالة;📧:email,إيميل;📨:mail,رسالة;"
        + "📦:box,شنطة;📫:mailbox,صندوق بريد;📝:note,مذكرة;📄:file,ملف;📑:file,ملف;"
        + "📊:chart,رسم بياني;📈:chart,زيادة;📉:chart,نقصان;📅:calendar,تقويم;📌:pin,دبوس;"
        + "📍:pin,مكان;📎:clip,مشبك;📏:ruler,مسطرة;✂️:scissors,مقص;🔒:lock,قفل;"
        + "🔓:unlock,فتح;🔑:key,مفتاح;🗝:key,مفتاح;🔨:hammer,شاكوش;🪛:screwdriver,مفك;"
        + "🔧:wrench,مفتاح;⚙️:gear,ترس;🧲:magnet,مغناطيس;🔍:search,بحث;🔎:search,بحث;"
        + "💊:pill,دوا;💉:syringe,حقنة;🩺:stethoscope,سماعة;🩹:bandage,لزقة;🚿:shower,دش;"
        + "🛁:bath,بانيو;🧼:soap,صابون;🧴:lotion,لوشن;🧹:broom,مقشة;🧺:basket,سبت;"
        + "🛒:cart,عربة;🎈:balloon,بالون;🎀:ribbon,فيونكة;🧸:teddy,دبدوب;🪑:chair,كرسي;"
        + "🚪:door,باب;🪟:window,شباك;🛏:bed,سرير;🚽:toilet,تواليت;👓:glasses,نضارة;"
        + "🕶:sunglasses,نضارة شمس;👔:tie,كرافتة;👕:shirt,تيشيرت;👖:jeans,بنطلون;🧥:coat,بالطو;"
        + "👗:dress,فستان;👠:heel,كعب;👟:shoe,جزمة;🧢:cap,كاب;👑:crown,تاج;💍:ring,خاتم;"
        + "💼:briefcase,شنطة شغل;🎒:backpack,شنطة مدرسة;🌂:umbrella,شمسية;☂️:umbrella,شمسية",

        "❤️:heart,قلب;💔:broken,قلب مكسور;✅:check,صح;☑️:check,تم;✔️:check,صح;❌:cross,غلط;"
        + "❎:cross,غلط;➕:plus,زائد;➖:minus,ناقص;➗:divide,قسمة;✖️:multiply,ضرب;♾:infinity,لانهاية;"
        + "‼️:exclamation,تعجب;⁉️:question,استفهام;❓:question,سؤال;❔:question,سؤال;❗:exclamation,تعجب;"
        + "❕:exclamation,تعجب;💯:hundred,مية;🔴:red,أحمر;🟠:orange,برتقالي;🟡:yellow,أصفر;"
        + "🟢:green,أخضر;🔵:blue,أزرق;🟣:purple,بنفسجي;⚫:black,أسود;⚪:white,أبيض;"
        + "🟤:brown,بني;🔺:triangle,مثلث;🔻:triangle,مثلث;🔶:diamond,معين;🔷:diamond,معين;"
        + "🔸:diamond,معين;🔹:diamond,معين;🔳:square,مربع;🔲:square,مربع;▪️:square,مربع;"
        + "▫️:square,مربع;◾:square,مربع;◽:square,مربع;🔘:radio,دايرة;🔈:speaker,سماعة;"
        + "🔇:mute,صامت;🔔:bell,جرس;🔕:bell,صامت;📢:megaphone,إعلان;📣:megaphone,هتاف;"
        + "💬:speech,كلام;💭:thought,تفكير;🗯:anger,غضب;♻️:recycle,إعادة تدوير;⚠️:warning,تحذير;"
        + "🚸:children,أطفال;⛔:no entry,ممنوع;🚫:prohibited,ممنوع;💤:sleep,نوم;🆗:ok,تمام;"
        + "🆒:cool,تمام;🆕:new,جديد;🔝:top,أعلى;🔜:soon,قريب;🔙:back,رجوع;©️:copyright,حقوق;"
        + "®️:registered,مسجل;™️:trademark,علامة;🔟:ten,عشرة;🔢:numbers,أرقام;🔠:letters,حروف;"
        + "⏱:timer,مؤقت;⏲:timer,مؤقت;🕐:clock,ساعة;🕒:clock,ساعة;🕕:clock,ساعة;🕘:clock,ساعة;"
        + "♠️:spade,كوبا;♥️:heart,قلب;♦️:diamond,ديناري;♣️:club,سباتي;🀄:mahjong,ماهجونج;"
        + "🎴:cards,كوتشينة;🔮:crystal,بلورة;🧿:nazar,خرزة زرقاء;📿:beads,سبحة;🪬:hamsa,خمسة;"
        + "☪️:islam,إسلام;✡️:star,نجمة;☸️:dharma,بوذية;🕉:om,أوم;☦️:cross,صليب;⛎:ophiuchus,الحواء",

        "🇪🇬:egypt,مصر;🇸🇦:saudi,السعودية;🇦🇪:uae,الإمارات;🇰🇼:kuwait,الكويت;🇶🇦:qatar,قطر;"
        + "🇧🇭:bahrain,البحرين;🇴🇲:oman,عمان;🇯🇴:jordan,الأردن;🇱🇧:lebanon,لبنان;🇸🇾:syria,سوريا;"
        + "🇮🇶:iraq,العراق;🇵🇸:palestine,فلسطين;🇾🇪:yemen,اليمن;🇸🇩:sudan,السودان;🇱🇾:libya,ليبيا;"
        + "🇹🇳:tunisia,تونس;🇩🇿:algeria,الجزائر;🇲🇦:morocco,المغرب;🇲🇷:mauritania,موريتانيا;"
        + "🇸🇴:somalia,الصومال;🇩🇯:djibouti,جيبوتي;🇰🇲:comoros,جزر القمر;🇺🇸:usa,أمريكا;"
        + "🇬🇧:uk,بريطانيا;🇫🇷:france,فرنسا;🇩🇪:germany,ألمانيا;🇮🇹:italy,إيطاليا;🇪🇸:spain,إسبانيا;"
        + "🇹🇷:turkey,تركيا;🇷🇺:russia,روسيا;🇨🇳:china,الصين;🇯🇵:japan,اليابان;🇰🇷:korea,كوريا;"
        + "🇮🇳:india,الهند;🇵🇰:pakistan,باكستان;🇧🇷:brazil,البرازيل;🇨🇦:canada,كندا;🇦🇺:australia,أستراليا;"
        + "🇳🇱:netherlands,هولندا;🇸🇪:sweden,السويد;🇨🇭:switzerland,سويسرا;🇬🇷:greece,اليونان;"
        + "🏳️:white flag,علم أبيض;🏴:black flag,علم أسود;🏁:finish,خط النهاية;🚩:flag,علم;"
        + "🎌:flags,أعلام;🏴‍☠️:pirate,قراصنة"
    };

    static List<String> all() {
        List<String> out = new ArrayList<>();
        for (String block : DATA) {
            for (String entry : block.split(";")) {
                int i = entry.indexOf(':');
                if (i > 0) out.add(entry.substring(0, i));
            }
        }
        return out;
    }

    static List<String> category(int c) {
        List<String> out = new ArrayList<>();
        for (String entry : DATA[c].split(";")) {
            int i = entry.indexOf(':');
            if (i > 0) out.add(entry.substring(0, i));
        }
        return out;
    }

    /** Matches an emoji against a search term, in Arabic or English. */
    static boolean matches(String entry, String q) {
        int i = entry.indexOf(':');
        if (i < 0) return false;
        String emoji = entry.substring(0, i);
        if (emoji.contains(q)) return true;
        String keys = entry.substring(i + 1).toLowerCase();
        for (String k : keys.split(",")) {
            if (!k.isEmpty() && (k.contains(q) || q.contains(k))) return true;
        }
        return false;
    }

    static List<String> search(String query) {
        List<String> out = new ArrayList<>();
        String q = query.trim().toLowerCase();
        if (q.isEmpty()) return all();
        for (String block : DATA) {
            for (String entry : block.split(";")) {
                if (matches(entry, q)) {
                    int i = entry.indexOf(':');
                    if (i > 0) out.add(entry.substring(0, i));
                }
            }
        }
        return out;
    }

    /** The grid adapter: big emoji, even cells, no image assets. */
    static class Grid extends BaseAdapter {
        final Context c;
        List<String> items;
        final float sizeSp;

        Grid(Context c, List<String> items, float sizeSp) {
            this.c = c;
            this.items = items;
            this.sizeSp = sizeSp;
        }

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View reuse, ViewGroup parent) {
            TextView t;
            if (reuse instanceof TextView) {
                t = (TextView) reuse;
            } else {
                t = new TextView(c);
                t.setGravity(Gravity.CENTER);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
                t.setPadding(0, dp(6), 0, dp(6));
            }
            t.setText(items.get(i));
            return t;
        }

        int dp(float v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }
    }

    public static void show(final Context c, final Pick pick) {
        final Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(C_WHITE);
        bg.setCornerRadii(new float[]{dp(c, 18), dp(c, 18), dp(c, 18), dp(c, 18), 0, 0, 0, 0});
        root.setBackground(bg);

        final EditText search = new EditText(c);
        search.setHint("ابحث عن إيموجي…");
        search.setHintTextColor(C_HINT);
        search.setTextColor(C_TEXT);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        search.setSingleLine(true);
        search.setBackground(round(c, C_LIGHT, 16, C_LINE));
        search.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(c, 40));
        slp.setMargins(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 6));
        root.addView(search, slp);

        final HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout tabs = new LinearLayout(c);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(c, 8), 0, dp(c, 8), dp(c, 4));
        hs.addView(tabs);
        root.addView(hs, new LinearLayout.LayoutParams(-1, -2));

        final GridView grid = new GridView(c);
        grid.setNumColumns(8);
        grid.setVerticalScrollBarEnabled(true);
        grid.setPadding(dp(c, 6), 0, dp(c, 6), dp(c, 8));
        grid.setClipToPadding(false);
        root.addView(grid, new LinearLayout.LayoutParams(-1, dp(c, 300)));

        final int[] current = {0};
        final Grid[] adapter = {new Grid(c, category(0), 26)};
        grid.setAdapter(adapter[0]);

        for (int i = 0; i < NAMES.length; i++) {
            final int idx = i;
            TextView tab = new TextView(c);
            tab.setText(NAMES[i]);
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tab.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 6));
            tab.setOnClickListener(v -> {
                current[0] = idx;
                search.setText("");
                adapter[0] = new Grid(c, category(idx), 26);
                grid.setAdapter(adapter[0]);
                grid.setSelection(0);
                for (int k = 0; k < tabs.getChildCount(); k++) {
                    TextView t = (TextView) tabs.getChildAt(k);
                    t.setTextColor(k == idx ? C_GREEN : C_HINT);
                    t.setBackground(k == idx ? round(c, C_LIGHT, 12, C_LINE) : null);
                }
            });
            tabs.addView(tab);
            if (i == 0) {
                tab.setTextColor(C_GREEN);
                tab.setBackground(round(c, C_LIGHT, 12, C_LINE));
            } else {
                tab.setTextColor(C_HINT);
            }
        }

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int cc) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int cc) {}
            @Override public void afterTextChanged(Editable e) {
                String q = e.toString();
                adapter[0] = new Grid(c, q.trim().isEmpty() ? category(current[0]) : search(q), 26);
                grid.setAdapter(adapter[0]);
                grid.setSelection(0);
            }
        });

        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                String emoji = adapter[0].items.get(pos);
                d.dismiss();
                pick.onPick(emoji);
            }
        });

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
        }
        d.show();
        Window w2 = d.getWindow();
        if (w2 != null) {
            w2.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w2.setGravity(Gravity.BOTTOM);
        }
    }

    static GradientDrawable round(Context c, int fill, int radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, 1), stroke);
        return g;
    }

    static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }
}
