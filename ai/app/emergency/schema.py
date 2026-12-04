"""Structured observations extracted from the caller's text."""

from typing import Generic, Literal, TypeVar

from pydantic import BaseModel, ConfigDict, Field, create_model, model_validator


FLAG_DEFINITIONS = {
    "digit_amputation": "A finger, fingertip or toe is reported cut OFF, severed or partially amputated (صباعي اتقطع، الماكينة قطعتلي صباعي). جرح في صباعي / اتجرح صباعي / في جرح في صباعي من الماكينة means a wound ON a finger, NOT a severed finger: OMIT this flag unless loss of the digit is stated. A wound does not explicitly deny amputation either. صباعي اتكسر / broken finger is a fracture, NOT an amputation. Do not infer bleeding severity, entrapment, stabbing or violence.",
    "machinery_entrapment": "A person or body part is currently caught, pinned or being crushed by machinery or an industrial load (إيده محشورة في الماكينة، محشور تحت حمولة). Broken equipment alone, a past released injury, or an empty machine is insufficient. Do not assume bleeding or unconsciousness.",
    "chemical_exposure": "A person reportedly breathed industrial chemical fumes or had a chemical splash/contact on skin or eyes (استنشق أبخرة كيماويات، مادة كاوية دخلت في عينه). A nearby sealed container or spill without stated human contact is insufficient. Do not infer poisoning, burns or breathing difficulty.",
    "confined_space_incident": "A person is trapped, missing, unresponsive or in reported danger inside an industrial tank, silo, pit or similar confined space (محبوس جوه خزان، عامل مش بيرد جوه صومعة). Routine entry/work alone is insufficient. Do not infer gas, oxygen deficiency or collapse.",
    "electrical_hazard": "Caller reports an exposed live wire, arcing electrical equipment or an explicitly unsafe electrical installation (سلك كهربا مكشوف ولسه فيه تيار، شرر من لوحة الكهربا). Routine electrical work or an isolated faulty machine alone is insufficient. This does not establish a person received an electric shock or a fire.",
    "breathing_absent": "Caller thinks the person isn't breathing (مش بيتنفس، مفيش نفس، مش حاسس بنَفَسه).",
    "breathing_difficulty": "Person is struggling to breathe (نَفَسه ضيق، مش قادر ياخد نَفَسه).",
    "responds_to_voice": "Person responds when spoken to. Use no for مش بيرد، مبيردش، ما بيردش.",
    "lost_consciousness": "Person blacked out or lost consciousness (أغمى عليه، فقد الوعي، غاب عن الوعي).",
    "severe_bleeding": "Heavy, continuous or uncontrolled bleeding (بينزف جامد، الدم مش بيقف).",
    "minor_bleeding": "Small amount of bleeding (نقط دم، دم بسيط).",
    "chest_pain": "Chest pain, pressure or tightness (وجع في صدره، حاسس بضغط على صدره).",
    "seizure_or_stiffness": "Convulsions, seizure or unusual body stiffness (بيتشنج، جسمه اتخشب).",
    "sudden_weakness_or_speech_change": "Sudden weakness or change in speech (لسانه تقل فجأة، دراعه ضعف فجأة). Dizziness (دايخ، حاسس بدوخة) alone is not weakness.",
    "choking": "Choking on food or an object (شرق بالأكل، حاجة وقفت في زوره).",
    "severe_pain": "Very intense pain (وجع جامد أوي، مش قادر يستحمل الوجع). Dizziness (دوخة) or an injury alone is not severe pain.",
    "road_crash": "Road collision or vehicle crash (عربيتين خبطوا في بعض). A vehicle hitting a person on foot is pedestrian_struck.",
    "pedestrian_struck": "Vehicle hit a person on foot (عربية خبطت واحد ماشي).",
    "high_speed_or_highway": "High speed or a highway is explicitly reported (على الطريق السريع، كانت ماشية بسرعة رهيبة).",
    "fall": "A PERSON fell or was dropped, including from a bed or chair (وقع، وقعت، وقع من على السرير). Something falling or spilling ON a person (الشاي وقع على رجلي، حاجة وقعت على إيده) is not a fall.",
    "fall_from_height": "Person fell from an elevated place (وقع من البلكونة، وقع من فوق السلم). A bed, chair or standing fall is fall, not fall_from_height.",
    "burn_or_scald": "Burn or scald to a person, including hot tea, water, oil or soup spilling on them (اتحرق، مية مغلية وقعت عليه، كنت بعمل شاي ووقع على رجلي، الزيت السخن اتكب على إيدها).",
    "poison_or_overdose": "Possible poisoning or overdose (خد جرعة زيادة، شرب مادة سامة).",
    "caustic_or_battery_swallowed": "Swallowed a corrosive substance or a battery (بلع بطارية، شرب كلور).",
    "submersion": "Person went under water (كان تحت المية، غرق).",
    "electric_shock": "Person received an electric shock (اتكهرب، الكهرباء مسكته).",
    "labour": "Person is in labour or giving birth (بتولد، عندها طلق).",
    "gunshot_or_stab": "Person has been shot or stabbed (اتضرب بالنار، اتطعن). Accidental cutting by a machine, laser, saw or knife is not a gunshot or stab wound.",
    "patient_present": "Someone is injured or unwell. Use no only if the caller says EVERYONE is unhurt; a caller saying only they are fine (أنا كويس) does not cover others.",
    "age_group": "Stated age group or an explicitly stated age supporting the category.",
    "victim_count": "Number of affected people. Use a category only when the caller gives a count or clear quantity.",
    "flames_visible": "Visible flames or a burning place are reported (شايف نار، في لهب، البيت بيولع، الشقة اتحرقت، في حريقة). Smoke alone doesn't establish flames.",
    "smoke_visible": "Visible smoke is reported (في دخان، دخان طالع). A smell alone doesn't establish visible smoke.",
    "explosion": "An explosion is reported (حصل انفجار، انفجرت).",
    "gas_or_fuel_leak": "Gas or fuel is reportedly leaking or a gas smell fills a place (الغاز بيسرب، ماسورة الغاز اتكسرت، البيت كله ريحة غاز). A leak in a home/flat also supports location_type=building.",
    "suspected_carbon_monoxide": "Caller suspects carbon monoxide or reports a carbon monoxide alarm.",
    "people_inside_or_trapped": "People are still inside the affected place or trapped (لسه جوا، محشورين).",
    "person_inside_not_answering": "A person still inside does not answer (لسه جوا ومش بيرد، محبوس ومش بيرد).",
    "everyone_out": "All affected occupants are reported out (كلهم خرجوا، كله بره). The caller saying only they got out (أنا خرجت) is not everyone.",
    "in_tunnel": "Incident is in a tunnel (جوه النفق، في النفق).",
    "structure_collapse": "A building or other structure collapsed (السقف وقع، العمارة انهارت).",
    "location_type": "Type of scene where the incident occurs. Do not use the caller's location if different.",
    "violence_in_progress": "A person is deliberately attacking someone now (بيضربه دلوقتي، لسه بيتخانقوا). Accidental injury by equipment, a crash or a vehicle hitting someone (including hit-and-run) is not violence. An armed person standing or waiting somewhere (واحد مسلح قدام الباب) is not violence unless an attack is described.",
    "weapon_present": "Caller reports a weapon at the incident (معاه سكينة، ماسك مطوة، معاه سنجة، شايل شومة، ماسك مسدس، معاهم سلاح، بيضرب بسيخ حديد، ماسك ماسورة). A blade, gun, club, iron rod, pipe or stick used or held during an attack or threat is a weapon. Ordinary tools or gas cylinders count only when reportedly used to attack or threaten; carrying/delivering equipment alone is not weapon evidence. A vehicle in a crash or hit-and-run is not a weapon. A kitchen knife or tool that cut someone by accident (بالغلط) is not a weapon. When the weapon is named, quote the words naming it (معاه مطوه), not only مسلح.",
    "threat_to_kill": "Someone is threatening to kill (بيقول هيقتلني، هدد يموّته).",
    "threat_to_harm": "A current threat or expressed intent to deliberately physically harm people, including burning an occupied place or preventing people escaping a threatened fire (بيهدد يأذيني، عاوز يحرق الناس). Death need not be mentioned. Not accidental injury, ordinary equipment carrying or a stated denial. Being armed or standing outside a door is not a threat unless the caller reports a threat or stated intent. A hypothetical or class question (what should someone do IF a person threatens..., لو شخص هدد) is not a threat; it supports not_an_emergency when the caller says nothing is happening.",
    "crime_in_progress": "Caller reports a crime happening now (بيسرقوا المحل دلوقتي).",
    "hit_and_run": "A driver fled after hitting a person or object (خبطه وهرب).",
    "road_blocked_or_hazard": "The caller reports a road blockage or traffic hazard (الطريق مقفول، في حاجة في نص الطريق).",
    "dangerous_driver": "Someone is driving dangerously (ماشي عكس الاتجاه، بيزجزج بين العربيات).",
    "missing_person": "Someone is reported missing (مش لاقيينه، اختفت).",
    "vulnerable_person_at_risk": "A vulnerable person and a risk to that person are both stated.",
    "large_crowd": "The caller describes a large crowd or many people at the scene (ناس كتير متجمعة، زحمة ناس كبيرة، السوق مليان ناس، والناس كتير).",
    "first_hand": "Caller explicitly saw or is directly witnessing the incident (أنا شايف ده، حصل قدامي).",
    "location_given": "Caller gives an identifiable incident location, or explicitly says they do not know it. 'Nobody can stop/catch him' (محدش عارف يمسكه) or a person's name is not about location.",
    "has_usable_detail": "Caller provides a concrete incident detail, or explicitly says they cannot provide details.",
    "not_an_emergency": "Caller explicitly describes a non-emergency request or says the report is a joke. Playing or joking around when an accident happened (كنت بهزر معاه ووقع) is NOT a joke report.",
    "allergy_reported": "Caller explicitly reports a current allergy or allergic reaction (حساسية). Do not diagnose from a rash alone; medical history alone is insufficient.",
    "animal_bite": "An animal bit a person (حيوان عض حد). A chase or scratch alone is not a bite.",
    "heat_exposure": "Current incident involves exposure to intense environmental heat or sun (حر شديد، الشمس الحارقة); not fever alone.",
    "pregnancy_bleeding": "Vaginal bleeding during a stated pregnancy (حامل وعندها نزيف مهبلي). A cut elsewhere on a pregnant person does not count.",
    "diabetes_related_problem": "Caller reports a current diabetes or blood-sugar problem (هبوط سكر، السكر عالي). History of diabetes or shaking alone is insufficient.",
    "water_flooding": "Water is flooding an area (ميه بتغرق المكان). Not a fuel spill or a small unidentified puddle.",
    "chemical_spill": "A chemical substance spilled or leaked (مادة كيميائية اتكبت). Do not assume fuel, poisoning, ingestion or fire.",
    "lift_entrapment": "People are trapped in a lift/elevator (محبوسين في الأسانسير). A broken or alarming empty lift alone is insufficient.",
    "stalking_or_harassment": "Caller reports current unwanted pursuit, stalking or harassment (بيتتبعني، بيتحرش بيا). Do not assume a weapon, violence or death threat.",
    "suspicious_package": "Caller identifies a suspicious parcel/package (طرد مشبوه). An ordinary package alone is insufficient; do not assume explosives.",
    "arson_attempt": "A named or described PERSON is currently deliberately starting or trying to start a destructive fire (بيحاول يولع البيت عمدا، واحد بيرش بنزين وعاوز يولع). A fire with no stated deliberate actor (البيت اتحرق، الشقة ولعت) is a fire, NOT arson. A future threat or unknown fire cause alone is insufficient; attempts need not have flames.",
    "caller_is_patient": "The caller is the injured or ill person and describes it in the first person (أغمى عليا، صباعي اتكسر، اتعورت، I fell). Not when describing someone else (أخويا، ابني، he, she).",
    "suspect_name_given": "Caller states the NAME of the person causing harm (اسمه إبراهيم، ده جارنا حمادة). Quote the name exactly. Only yes or omit: whether anyone can catch or stop him (محدش عارف يمسكه) is NOT about his name.",
    "fracture": "A bone is reported broken or cracked (رجله اتكسرت، صباعي اتكسر، عضمة مكسورة). Pain or a fall alone does not establish a fracture.",
    "head_injury": "A person hit their head or fell/was dropped onto their head (وقع على دماغه، اتخبط في راسه). Do not infer unconsciousness, bleeding or severity.",
    "weapon_assault": "A person is currently attacking or attempting to strike/shoot someone with a weapon (بيضرب حد بسلاح، بيضربه بسيخ حديد). Carrying a weapon alone or a past video is insufficient; do not assume a wound.",
}

Value = TypeVar("Value")
BinaryValue = Literal["yes", "no", "unknown"]
AgeValue = Literal["infant", "child", "adult", "elderly", "unknown"]
CountValue = Literal["one", "several", "many", "unknown"]
LocationValue = Literal["building", "vehicle", "outdoors", "unknown"]


class Observation(BaseModel, Generic[Value]):
    model_config = ConfigDict(extra="forbid", strict=True)

    value: Value
    evidence: str
    said_by_caller: bool

    @model_validator(mode="after")
    def check_caller_evidence(self):
        if self.value == "unknown":
            if self.evidence or self.said_by_caller:
                raise ValueError("An unknown observation must have empty evidence and said_by_caller=false")
        elif not self.evidence.strip() or not self.said_by_caller:
            raise ValueError("A known observation requires a quote and said_by_caller=true")
        return self


CATEGORICAL_VALUES = {"age_group": AgeValue, "victim_count": CountValue, "location_type": LocationValue}


def observation_field(name):
    observation = Observation[CATEGORICAL_VALUES.get(name, BinaryValue)]
    return observation, Field(
        default_factory=lambda: observation(value="unknown", evidence="", said_by_caller=False),
    )


Flags = create_model(
    "Flags", __config__=ConfigDict(extra="forbid"),
    **{name: observation_field(name) for name in FLAG_DEFINITIONS},
)
