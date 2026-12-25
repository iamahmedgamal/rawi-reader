"""Research-only deterministic narration plan; no engine calls or model weights."""
from dataclasses import dataclass
from enum import Enum
import re
import unicodedata

class Dialect(str, Enum):
    MSA = "arb"
    EGYPTIAN = "arz"
    ENGLISH = "en"
    UNKNOWN = "unknown"

@dataclass(frozen=True)
class Role:
    key: str
    sid: int
    # Reserved for independently validated, rights-cleared EGY engine identity.
    egyptian_voice: str | None = None

@dataclass(frozen=True)
class Span:
    start: int
    end: int
    text: str
    role: str
    dialect: Dialect
    engine: str | None
    voice: str | None
    status: str

ARABIC = re.compile(r"[\u0600-\u06ff\u0750-\u077f\u08a0-\u08ff]")
LATIN = re.compile(r"[A-Za-z]")
EGY_HINTS = {"ازيك","عامل","النهارده","النهاردة","دلوقتي","بكرة","مفيش","عايز","مش","بتاع","علشان","أوي","اوي","كده","هتروح"}
MSA_HINTS = {"الذي","التي","ليس","هذه","هؤلاء","سوف","لذلك","أين","كيف","يرجى","ينبغي","حينما"}
def words(text: str) -> set[str]:
    return set(re.findall(r"[^\W\d_]+", ''.join(c for c in unicodedata.normalize("NFKC",text) if not unicodedata.combining(c))))

def dialect_hint(text: str) -> tuple[Dialect, ...]:
    """Advisory only: mixed and ambiguous Arabic always need explicit profile."""
    tokens = words(text)
    a = sum(w in EGY_HINTS for w in tokens)
    b = sum(w in MSA_HINTS for w in tokens)
    if not any(ARABIC.search(c) and c.isalpha() for c in text):
        return (Dialect.ENGLISH,) if LATIN.search(text) else (Dialect.UNKNOWN,)
    if a >= 2 and b == 0:
        return (Dialect.EGYPTIAN,)
    if b >= 2 and a == 0:
        return (Dialect.MSA,)
    if a and b:
        return (Dialect.EGYPTIAN,Dialect.MSA)
    return (Dialect.UNKNOWN,)

def script_spans(text: str, arabic: Dialect) -> list[tuple[int,int,Dialect]]:
    """Keep contiguous scripts; neutral characters attach to a neighboring span; offsets untouched."""
    boundaries: list[tuple[int,Dialect]] = []
    active: Dialect | None = None
    for i,c in enumerate(text):
        if c.isalpha():
            d = arabic if ARABIC.search(c) else Dialect.ENGLISH if LATIN.search(c) else Dialect.UNKNOWN
            if d != active:
                boundaries.append((i if active is not None else 0,d))
                active=d
    if not boundaries:
        return [(0,len(text),Dialect.UNKNOWN)] if text else []
    return [(i, boundaries[k+1][0] if k+1 < len(boundaries) else len(text), d) for k,(i,d) in enumerate(boundaries)]

def route(text: str, role: Role, arabic: Dialect, *, approved_egyptian: bool=False) -> list[Span]:
    """Strict: stable role ID, same Supertonic sid for MSA/EN, never label MSA as EGY."""
    if role.sid not in range(10):
        raise ValueError("role needs a valid 0..9 preset")
    if arabic not in (Dialect.MSA,Dialect.EGYPTIAN,Dialect.UNKNOWN):
        raise ValueError("Arabic profile must be explicit MSA/EGY/UNKNOWN")
    result=[]
    for i,j,d in script_spans(text, arabic):
        if d in (Dialect.MSA,Dialect.ENGLISH):
            engine,voice,status="supertonic3",str(role.sid),"candidate"
        elif d == Dialect.EGYPTIAN:
            if approved_egyptian and role.egyptian_voice is not None:
                engine,voice,status="egyptian_provider",role.egyptian_voice,"unverified_identity_bridge"
            else:
                engine,voice,status=None,None,"blocked_egyptian_not_approved"
        else:
            engine,voice,status=None,None,"needs_language_confirmation"
        result.append(Span(i,j,text[i:j],role.key,d,engine,voice,status))
    assert ''.join(s.text for s in result)==text
    return result

def chapter_plan(lines: list[tuple[str,str,Dialect]], cast: dict[str,Role], narrator: Role):
    """Character labels must be explicit; unknown attribution uses narrator with an audit marker."""
    return [(label if label in cast else "unassigned_narrator", route(text,cast.get(label,narrator),dialect)) for label,text,dialect in lines]

def render_allowed(plan: list[Span]) -> bool:
    # Never output a partial sentence silently if one required span is unsupported.
    return bool(plan) and all(s.status=="candidate" for s in plan)
